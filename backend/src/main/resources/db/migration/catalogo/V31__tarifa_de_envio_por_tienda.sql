-- Cada tienda afiliada cobra su propio envío.
--
-- Sin costo, vale la tarifa de SmartZone: así una tienda recién abierta ya puede vender.
-- Con costo y sin umbral, el envío nunca es gratis.
ALTER TABLE catalogo.tienda_afiliada
    ADD COLUMN costo_envio        NUMERIC(8, 2),
    ADD COLUMN envio_gratis_desde NUMERIC(10, 2);

ALTER TABLE catalogo.tienda_afiliada ADD CONSTRAINT ck_tienda_afiliada_envio CHECK (
    (costo_envio IS NULL AND envio_gratis_desde IS NULL)
    OR (costo_envio IS NOT NULL AND costo_envio >= 0
        AND (envio_gratis_desde IS NULL OR envio_gratis_desde > 0)));
