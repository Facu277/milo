-- =====================================================================
-- V3_1__seed_cbu_empleado_servicio.sql   (db/seed-dev: SOLO dev y test)
-- Datos de demo (docs/05) que dependen del esquema de V3. Corre después de
-- V3 y antes de V4. En producción esta versión no existe.
--   1. CBU de los negocios del seed.
--   2. Habilitaciones empleado_servicio coherentes con TRN-101..105.
--   3. Agendas extra de la Barbería para las nuevas habilitaciones.
-- =====================================================================

-- ---------------------------------------------------------------------
-- 1. CBU (docs/05). Centro Kinésico Integral queda sin CBU.
-- ---------------------------------------------------------------------
UPDATE negocios SET cbu = '0000003100045892104412'
WHERE id = '10000000-0000-0000-0000-000000000001';

UPDATE negocios SET cbu = '0000003100099123450088'
WHERE id = '10000000-0000-0000-0000-000000000002';

-- ---------------------------------------------------------------------
-- 2. empleado_servicio, coherente con docs/05 y con los turnos TRN-101..105:
--   Sofía  -> SRV-01 Limpieza Facial (TRN-101), SRV-03 Lifting (TRN-103)
--   Camila -> SRV-02 Manicuría (TRN-102)
--   Lucas  -> SRV-04 Corte Clásico + Barba (TRN-104), SRV-05 Fade
--   Diego  -> SRV-05 Fade (TRN-105), SRV-04 Corte Clásico + Barba
-- ---------------------------------------------------------------------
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
-- 3. Agendas para las nuevas habilitaciones de la Barbería (negocio 2,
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
