-- =====================================================================
-- V3__cbu_consentimiento_negocio_empleado_servicio.sql
-- Ajustes de modelo posteriores a v0.1.0 (V1 y V2 no se modifican):
--   1. negocios.cbu: CBU de 22 dígitos separado del alias (cbu_alias).
--   2. negocios: consentimiento Ley 25.326 art. 5 del titular del negocio.
--   3. empleado_servicio: qué servicios puede prestar cada empleado
--      (+ agendas de la Barbería para las nuevas habilitaciones).
--   4. Índice único parcial anti-duplicado del RECORDATORIO_48HS.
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

-- Seed (docs/05). Centro Kinésico Integral queda sin CBU.
UPDATE negocios SET cbu = '0000003100045892104412'
WHERE id = '10000000-0000-0000-0000-000000000001';

UPDATE negocios SET cbu = '0000003100099123450088'
WHERE id = '10000000-0000-0000-0000-000000000002';

-- ---------------------------------------------------------------------
-- 2. negocios: consentimiento expreso Ley 25.326 art. 5 (docs/04).
--   Se agregan nullable, se completan las filas existentes (consentimiento
--   registrado al momento del alta = created_at) y recién después se
--   impone NOT NULL y el CHECK, igual que en clientes.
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

-- Seed coherente con docs/05 y con los turnos TRN-101..105:
--   Sofía  -> SRV-01 Limpieza Facial (TRN-101), SRV-03 Lifting (TRN-103)
--   Camila -> SRV-02 Manicuría (TRN-102)
--   Lucas  -> SRV-04 Corte Clásico + Barba (TRN-104), SRV-05 Fade
--   Diego  -> SRV-05 Fade (TRN-105), SRV-04 Corte Clásico + Barba
INSERT INTO empleado_servicio (empleado_id, servicio_id, negocio_id) VALUES
    ('20000000-0000-0000-0000-000000000002', '40000000-0000-0000-0000-000000000001',
     '10000000-0000-0000-0000-000000000001'),
    ('20000000-0000-0000-0000-000000000002', '40000000-0000-0000-0000-000000000003',
     '10000000-0000-0000-0000-000000000001'),
    ('20000000-0000-0000-0000-000000000003', '40000000-0000-0000-0000-000000000002',
     '10000000-0000-0000-0000-000000000001'),
    ('20000000-0000-0000-0000-000000000005', '40000000-0000-0000-0000-000000000004',
     '10000000-0000-0000-0000-000000000002'),
    ('20000000-0000-0000-0000-000000000005', '40000000-0000-0000-0000-000000000005',
     '10000000-0000-0000-0000-000000000002'),
    ('20000000-0000-0000-0000-000000000004', '40000000-0000-0000-0000-000000000005',
     '10000000-0000-0000-0000-000000000002'),
    ('20000000-0000-0000-0000-000000000004', '40000000-0000-0000-0000-000000000004',
     '10000000-0000-0000-0000-000000000002');

-- ---------------------------------------------------------------------
-- 3b. Agendas para las nuevas habilitaciones de la Barbería (negocio 2,
--   duración flexible: la duración sale de duracion_personalizada_minutos).
--   En V2 la agenda de Lucas está atada a SRV-04 y la de Diego a SRV-05;
--   sin estas franjas, Lucas-Fade y Diego-Corte Clásico no serían reservables.
--   Mismos días, horario e intervalo que su agenda existente; duraciones
--   dentro de los rangos de docs/05 (Fade 30-45, Corte Clásico 45-60).
--   UUID determinista: 50000000-0000-0000-0001-00000000EEDD (grupo 0001 =
--   segunda franja del empleado; EE = sufijo del empleado, DD = día ISO).
--     Lucas -> SRV-05 Fade:          mar-sáb 10:00-20:00, 40 min, buffer 10.
--     Diego -> SRV-04 Corte Clásico: mar-sáb 11:00-20:00, 55 min, buffer 5.
-- ---------------------------------------------------------------------
INSERT INTO agendas_empleado (id, negocio_id, empleado_id, servicio_id, dia_semana,
                              hora_inicio, hora_fin, intervalo_minutos,
                              duracion_personalizada_minutos)
SELECT ('50000000-0000-0000-0001-0000000005' || lpad(d::text, 2, '0'))::uuid,
       '10000000-0000-0000-0000-000000000002', '20000000-0000-0000-0000-000000000005',
       '40000000-0000-0000-0000-000000000005',
       d, TIME '10:00', TIME '20:00', 10, 40
FROM generate_series(2, 6) AS d;

INSERT INTO agendas_empleado (id, negocio_id, empleado_id, servicio_id, dia_semana,
                              hora_inicio, hora_fin, intervalo_minutos,
                              duracion_personalizada_minutos)
SELECT ('50000000-0000-0000-0001-0000000004' || lpad(d::text, 2, '0'))::uuid,
       '10000000-0000-0000-0000-000000000002', '20000000-0000-0000-0000-000000000004',
       '40000000-0000-0000-0000-000000000004',
       d, TIME '11:00', TIME '20:00', 5, 55
FROM generate_series(2, 6) AS d;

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
