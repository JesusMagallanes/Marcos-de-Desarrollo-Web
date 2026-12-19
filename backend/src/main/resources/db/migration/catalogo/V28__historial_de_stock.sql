-- Historial de stock y stock mínimo.
--
-- Hasta ahora `producto.stock` era un número sin memoria: si no cuadraba, no había
-- forma de saber si fue una venta, una devolución o alguien que lo cambió a mano.

ALTER TABLE catalogo.producto
    ADD COLUMN stock_minimo INTEGER NOT NULL DEFAULT 5,
    ADD CONSTRAINT ck_producto_stock_minimo CHECK (stock_minimo >= 0);

CREATE TABLE catalogo.movimiento_stock (
    id                BIGSERIAL PRIMARY KEY,
    producto_id       BIGINT       NOT NULL,
    tipo              VARCHAR(12)  NOT NULL,
    -- Con signo: lo que entra suma y lo que sale resta. La suma de un producto es
    -- su stock.
    cantidad          INTEGER      NOT NULL,
    stock_resultante  INTEGER      NOT NULL,
    motivo            VARCHAR(200) NOT NULL,
    -- La compra que lo provocó, si fue una compra.
    referencia        VARCHAR(80),
    -- Quién lo hizo a mano. Nulo en compras y tareas automáticas.
    usuario_id        BIGINT,
    creado_en         TIMESTAMPTZ  NOT NULL DEFAULT now(),
    -- CASCADE solo alcanza a productos que nunca se vendieron: los demás tienen
    -- reservas, y esa clave foránea impide borrarlos.
    CONSTRAINT fk_movimiento_producto FOREIGN KEY (producto_id)
        REFERENCES catalogo.producto (id) ON DELETE CASCADE,
    CONSTRAINT ck_movimiento_tipo CHECK (tipo IN ('ALTA', 'RESERVA', 'DEVOLUCION', 'AJUSTE')),
    CONSTRAINT ck_movimiento_cantidad CHECK (cantidad <> 0),
    CONSTRAINT ck_movimiento_resultante CHECK (stock_resultante >= 0)
);

CREATE INDEX idx_movimiento_producto ON catalogo.movimiento_stock (producto_id, id DESC);

-- Punto de partida de lo que ya existía, para que la suma cuadre desde el primer
-- día. `producto` tiene RLS forzado: sin esta línea el SELECT no vería los que aún
-- no están aprobados.
SET LOCAL app.omitir_rls = 'on';

INSERT INTO catalogo.movimiento_stock (producto_id, tipo, cantidad, stock_resultante, motivo)
SELECT id, 'ALTA', stock, stock, 'Existencias al activar el historial'
FROM catalogo.producto
WHERE stock > 0;

-- Lo ven el personal y el dueño del producto. No hay política de UPDATE ni de
-- DELETE a propósito: el historial se añade, no se reescribe.
ALTER TABLE catalogo.movimiento_stock ENABLE ROW LEVEL SECURITY;
ALTER TABLE catalogo.movimiento_stock FORCE ROW LEVEL SECURITY;

CREATE POLICY movimiento_lectura ON catalogo.movimiento_stock
    FOR SELECT USING (
        catalogo.rls_es_staff()
        OR catalogo.rls_es_sistema()
        OR EXISTS (SELECT 1 FROM catalogo.producto p
                   WHERE p.id = movimiento_stock.producto_id
                     AND p.propietario_id = catalogo.rls_usuario_actual())
    );

CREATE POLICY movimiento_alta ON catalogo.movimiento_stock
    FOR INSERT WITH CHECK (
        catalogo.rls_es_staff()
        OR catalogo.rls_es_sistema()
        OR EXISTS (SELECT 1 FROM catalogo.producto p
                   WHERE p.id = movimiento_stock.producto_id
                     AND p.propietario_id = catalogo.rls_usuario_actual())
    );
