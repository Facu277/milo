-- =====================================================================
-- V3__cbu_consentimiento_negocio_empleado_servicio.sql
-- Ajustes de modelo posteriores a v0.1.0. SOLO esquema: aplica igual en
-- producción (base vacía, sin V2) y en dev/test (después del seed V2).
--   1. negocios.cbu: CBU de 22 dígitos separado del alias (cbu_alias).
--   2. negocios: consentimiento Ley 25.326 art. 5 del titular del negocio.
--   3. empleado_servicio: qué servicios puede prestar cada empleado.
--   4. Índice único parcial anti-duplicado del RECORDATORIO_48HS.
-- Los datos de demo asociados (CBU de los negocios del seed, habilitaciones
-- empleado_servicio y agendas extra de la Barbería) viven en
-- db/seed-dev/V3_1__seed_cbu_empleado_servicio.sql (solo dev y test).
-- =====================================================================

-- ---------------------------------------------------------------------
-- 1. negocios.cbu
--   Nullable (un negocio puede cobrar solo por Mercado Pago o estar en
--   alta). Si se informa, deben ser exactamente 22 dígitos numéricos.
--   cbu_alias queda exclusivamente para el alias de transferencia.
-- ---------------------------------------------------------------------
ALTER TABLE negocios
    ADD COLUMN cbu VARCHAR(22),
    ADD CONSTRAINT ck_negocios_cbu CHECK (cbu IS NULL OR cbu ~ '^[0-9]{22}$');

-- ---------------------------------------------------------------------
-- 2. negocios: consentimiento expreso Ley 25.326 art. 5 (docs/04).
--   Se agregan nullable, se completan las filas existentes (consentimiento
--   registrado al momento del alta = created_at) y recién después se
--   impone NOT NULL y el CHECK, igual que en clientes.
--   El backfill es genérico: con la tabla vacía (producción) no actualiza
--   nada; con el seed V2 (dev/test) completa los 3 negocios de docs/05.
-- ---------------------------------------------------------------------
ALTER TABLE negocios
    ADD COLUMN acepto_ley_25326     BOOLEAN,
    ADD COLUMN fecha_consentimiento TIMESTAMPTZ;

UPDATE negocios
SET acepto_ley_25326     = true,
    fecha_consentimiento = created_at
WHERE acepto_ley_25326 IS NULL OR fecha_consentimiento IS NULL;

ALTER TABLE negocios
    ALTER COLUMN acepto_ley_25326 SET NOT NULL,
    ALTER COLUMN fecha_consentimiento SET NOT NULL,
    ADD CONSTRAINT ck_negocios_consentimiento CHECK (acepto_ley_25326 = true);

-- ---------------------------------------------------------------------
-- 3. empleado_servicio: habilitación empleado -> servicio.
--   Gobierna qué servicios puede prestar cada usuario_negocio (EMPLEADO o
--   ADMIN que presta). usuarios_negocio.especializacion queda como
--   etiqueta descriptiva libre y NO gobierna asignaciones.
--   FKs compuestas contra las UNIQUE (id, negocio_id) de V1: empleado y
--   servicio deben pertenecer al mismo negocio (aislamiento multi-tenant
--   a nivel motor). Sin ON DELETE CASCADE, coherente con V1.
-- ---------------------------------------------------------------------
CREATE TABLE empleado_servicio (
    empleado_id UUID NOT NULL,
    servicio_id UUID NOT NULL,
    negocio_id  UUID NOT NULL REFERENCES negocios (id),
    CONSTRAINT pk_empleado_servicio PRIMARY KEY (empleado_id, servicio_id),
    CONSTRAINT fk_empleado_servicio_empleado FOREIGN KEY (empleado_id, negocio_id)
        REFERENCES usuarios_negocio (id, negocio_id),
    CONSTRAINT fk_empleado_servicio_servicio FOREIGN KEY (servicio_id, negocio_id)
        REFERENCES servicios (id, negocio_id)
);

-- La PK cubre búsquedas por empleado; estos índices cubren el tenant y la
-- pregunta inversa "qué empleados prestan este servicio" (reserva del cliente).
CREATE INDEX idx_empleado_servicio_negocio ON empleado_servicio (negocio_id);
CREATE INDEX idx_empleado_servicio_servicio ON empleado_servicio (servicio_id);

-- ---------------------------------------------------------------------
-- 4. Recordatorio de 48 hs: a lo sumo uno por turno.
--   Red de seguridad para el scheduler (y el disparo manual simulado):
--   si dos ejecuciones concurrentes intentan registrar el recordatorio
--   del mismo turno, la segunda falla en vez de duplicar el email.
--   Parcial: CONFIRMACION_TURNO / CANCELACION_EMPLEADO no se restringen.
-- ---------------------------------------------------------------------
CREATE UNIQUE INDEX uk_notificaciones_recordatorio_48hs
    ON notificaciones_simuladas (turno_id, tipo_evento)
    WHERE tipo_evento = 'RECORDATORIO_48HS';
