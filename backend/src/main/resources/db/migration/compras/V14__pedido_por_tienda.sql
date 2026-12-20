-- Un pedido, varias tiendas. El cliente paga una vez y cada tienda envía lo suyo.
--
-- `pedido_tienda` es la parte de cada una: de ella cuelgan sus productos y su envío, y
-- guarda lo que se cobró entonces, aunque la tienda cambie luego de nombre o de tarifa.
SET LOCAL app.omitir_rls = 'on';

CREATE TABLE compras.pedido_tienda (
    id             BIGSERIAL PRIMARY KEY,
    pedido_id      BIGINT         NOT NULL,
    -- El vendedor. NULL = la tienda madre, igual que en `catalogo.producto`.
    propietario_id BIGINT,
    tienda_nombre  VARCHAR(120)   NOT NULL,
    subtotal       NUMERIC(12, 2) NOT NULL,
    costo_envio    NUMERIC(12, 2) NOT NULL,
    -- Copiados del pedido: el vendedor los necesita y el pedido entero no puede verlo.
    contra_entrega BOOLEAN        NOT NULL,
    creado_en      TIMESTAMPTZ    NOT NULL,

    CONSTRAINT fk_pedido_tienda_pedido FOREIGN KEY (pedido_id)
        REFERENCES compras.pedido (id) ON DELETE CASCADE,
    CONSTRAINT uk_pedido_tienda UNIQUE NULLS NOT DISTINCT (pedido_id, propietario_id),
    CONSTRAINT ck_pedido_tienda_importes CHECK (subtotal >= 0 AND costo_envio >= 0)
);

CREATE INDEX idx_pedido_tienda_propietario ON compras.pedido_tienda (propietario_id);

-- Lo vendido hasta hoy lo envió la tienda madre: una parte por pedido.
INSERT INTO compras.pedido_tienda
    (pedido_id, propietario_id, tienda_nombre, subtotal, costo_envio, contra_entrega, creado_en)
SELECT p.id, NULL, 'SmartZone', p.subtotal, p.costo_envio, m.tipo <> 'MERCADOPAGO', p.creado_en
  FROM compras.pedido p
  JOIN compras.metodopago m ON m.id = p.metodopago_id;

ALTER TABLE compras.detalle_pedido ADD COLUMN pedido_tienda_id BIGINT;
UPDATE compras.detalle_pedido d SET pedido_tienda_id = t.id
  FROM compras.pedido_tienda t WHERE t.pedido_id = d.pedido_id;
ALTER TABLE compras.detalle_pedido ALTER COLUMN pedido_tienda_id SET NOT NULL;
ALTER TABLE compras.detalle_pedido ADD CONSTRAINT fk_detalle_pedido_tienda
    FOREIGN KEY (pedido_tienda_id) REFERENCES compras.pedido_tienda (id) ON DELETE CASCADE;
CREATE INDEX idx_detalle_pedido_tienda ON compras.detalle_pedido (pedido_tienda_id);

-- Un envío por parte, ya no uno por pedido.
ALTER TABLE compras.envios ADD COLUMN pedido_tienda_id BIGINT;
UPDATE compras.envios e SET pedido_tienda_id = t.id
  FROM compras.pedido_tienda t WHERE t.pedido_id = e.pedido_id;
ALTER TABLE compras.envios ALTER COLUMN pedido_tienda_id SET NOT NULL;
ALTER TABLE compras.envios ADD CONSTRAINT fk_envio_pedido_tienda
    FOREIGN KEY (pedido_tienda_id) REFERENCES compras.pedido_tienda (id) ON DELETE CASCADE;
ALTER TABLE compras.envios ADD CONSTRAINT uk_envio_pedido_tienda UNIQUE (pedido_tienda_id);
ALTER TABLE compras.envios DROP CONSTRAINT uk_envio_pedido;
CREATE INDEX idx_envio_pedido ON compras.envios (pedido_id);

-- El panel lista envíos. Un pedido comprado antes de que se pidiera la dirección no tiene
-- ninguno y desaparecería de la vista: se le pone uno, y que se vea que falta el dato.
INSERT INTO compras.envios (pedido_id, pedido_tienda_id, direccion)
SELECT t.pedido_id, t.id, 'Sin dirección registrada'
  FROM compras.pedido_tienda t
  JOIN compras.pedido p ON p.id = t.pedido_id
 WHERE p.estado IN ('CONFIRMADO', 'PAGADO', 'EN_TRANSITO', 'ENTREGADO')
   AND NOT EXISTS (SELECT 1 FROM compras.envios e WHERE e.pedido_id = p.id);

ALTER TABLE compras.envios DROP CONSTRAINT ck_envio_estado;
ALTER TABLE compras.envios ADD CONSTRAINT ck_envio_estado
    CHECK (estado_envio IN ('PENDIENTE', 'EN_TRANSITO', 'ENTREGADO', 'CANCELADO'));

-- El panel cambiaba el estado del pedido y no el del envío. Desde ahora manda el envío:
-- se pone al día con lo que ya decía su pedido.
UPDATE compras.envios e SET estado_envio = p.estado
  FROM compras.pedido p
 WHERE p.id = e.pedido_id AND p.estado IN ('EN_TRANSITO', 'ENTREGADO', 'CANCELADO');

-- ── Quién ve qué ──
-- La parte la ven quien compró, el personal y su vendedor. La política de `pedido` no
-- cambia: un vendedor no ve el pedido entero, ni qué se compró en otras tiendas.
ALTER TABLE compras.pedido_tienda ENABLE ROW LEVEL SECURITY;
ALTER TABLE compras.pedido_tienda FORCE ROW LEVEL SECURITY;

CREATE POLICY pedido_tienda_propio_o_staff ON compras.pedido_tienda
    USING (EXISTS (
        SELECT 1 FROM compras.pedido p
        WHERE p.id = pedido_tienda.pedido_id
          AND (p.usuario_id = compras.rls_usuario_actual()
               OR compras.rls_es_staff() OR compras.rls_es_sistema())))
    WITH CHECK (EXISTS (
        SELECT 1 FROM compras.pedido p
        WHERE p.id = pedido_tienda.pedido_id
          AND (p.usuario_id = compras.rls_usuario_actual()
               OR compras.rls_es_staff() OR compras.rls_es_sistema())));

-- Solo leer: el vendedor mueve su envío a través del servicio, que comprueba el paso.
CREATE POLICY pedido_tienda_vendedor ON compras.pedido_tienda
    FOR SELECT USING (propietario_id = compras.rls_usuario_actual());

CREATE POLICY detalle_pedido_vendedor ON compras.detalle_pedido
    FOR SELECT USING (EXISTS (
        SELECT 1 FROM compras.pedido_tienda t
        WHERE t.id = detalle_pedido.pedido_tienda_id
          AND t.propietario_id = compras.rls_usuario_actual()));

CREATE POLICY envio_vendedor ON compras.envios
    FOR SELECT USING (EXISTS (
        SELECT 1 FROM compras.pedido_tienda t
        WHERE t.id = envios.pedido_tienda_id
          AND t.propietario_id = compras.rls_usuario_actual()));
