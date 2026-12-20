-- Cada vendedor con su propia tienda dentro de SmartZone.
--
-- No confundir con `tienda`, que es una sola fila: los datos de la tienda madre.
-- Aquí hay una por vendedor, con su página pública en /tienda/<slug>.
CREATE TABLE catalogo.tienda_afiliada (
    id                 BIGSERIAL PRIMARY KEY,
    -- Sin clave foránea: el usuario es del módulo `usuarios`. Es el mismo id que
    -- `producto.propietario_id`, y por él se sabe qué productos son de la tienda.
    propietario_id     BIGINT        NOT NULL,
    nombre             VARCHAR(120)  NOT NULL,
    slug               VARCHAR(120)  NOT NULL,
    descripcion        VARCHAR(1000),
    logo_url           VARCHAR(1000),
    portada_url        VARCHAR(1000),
    informacion_envio  VARCHAR(500),
    estado             VARCHAR(12)   NOT NULL DEFAULT 'ACTIVA',
    motivo_suspension  VARCHAR(500),
    creada_en          TIMESTAMPTZ   NOT NULL DEFAULT now(),

    CONSTRAINT uk_tienda_afiliada_propietario UNIQUE (propietario_id),
    CONSTRAINT uk_tienda_afiliada_slug UNIQUE (slug),
    CONSTRAINT ck_tienda_afiliada_estado CHECK (
        (estado = 'ACTIVA' AND motivo_suspension IS NULL)
        OR (estado = 'SUSPENDIDA' AND motivo_suspension IS NOT NULL))
);

-- «Tecno Lima» y «tecno lima» serían la misma tienda para quien compra.
CREATE UNIQUE INDEX uk_tienda_afiliada_nombre ON catalogo.tienda_afiliada (lower(nombre));

-- Escriben terceros, así que cada uno solo toca la suya. La lectura es abierta, como
-- en `valoracion`: es vitrina, y el servicio decide que una suspendida no se enseñe.
ALTER TABLE catalogo.tienda_afiliada ENABLE ROW LEVEL SECURITY;
ALTER TABLE catalogo.tienda_afiliada FORCE ROW LEVEL SECURITY;

CREATE POLICY tienda_afiliada_lectura ON catalogo.tienda_afiliada
    FOR SELECT USING (true);

CREATE POLICY tienda_afiliada_alta ON catalogo.tienda_afiliada
    FOR INSERT WITH CHECK (
        propietario_id = catalogo.rls_usuario_actual()
        OR catalogo.rls_es_staff()
        OR catalogo.rls_es_sistema());

CREATE POLICY tienda_afiliada_edicion ON catalogo.tienda_afiliada
    FOR UPDATE USING (
        propietario_id = catalogo.rls_usuario_actual()
        OR catalogo.rls_es_staff()
        OR catalogo.rls_es_sistema());

CREATE POLICY tienda_afiliada_baja ON catalogo.tienda_afiliada
    FOR DELETE USING (catalogo.rls_es_staff() OR catalogo.rls_es_sistema());

-- Al suspender una tienda, sus productos a la venta pasan a SUSPENDIDO. Como toda la
-- web (y RLS) enseña solo lo APROBADO, desaparecen de golpe; al reactivarla, vuelven.
ALTER TABLE catalogo.producto DROP CONSTRAINT ck_producto_moderacion;
ALTER TABLE catalogo.producto ADD CONSTRAINT ck_producto_moderacion
    CHECK (estado_moderacion IN ('PENDIENTE', 'APROBADO', 'RECHAZADO', 'SUSPENDIDO'));
