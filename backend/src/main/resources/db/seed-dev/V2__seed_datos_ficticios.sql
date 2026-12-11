-- =====================================================================
-- V2__seed_datos_ficticios.sql   (db/seed-dev: SOLO perfiles dev y test)
-- Dataset ficticio del MVP (docs/05). Esta carpeta solo está en
-- spring.flyway.locations de application-dev.yml y application-test.yml;
-- en producción (perfil prod) no existe la versión 2 y Flyway salta de V1 a V3.
-- Determinista:
--   * UUIDs fijos con prefijo por tabla:
--       0000... owners | 1000... negocios | 2000... usuarios_negocio
--       3000... clientes | 4000... servicios | 5000... agendas | 6000... turnos
--   * Fechas relativas a la hora local de Argentina, calculadas en el
--     momento en que Flyway aplica esta migración (se aplica UNA sola vez:
--     para "refrescar" hoy/mañana/48 hs hay que recrear la base).
--   * Contraseñas: hashes BCrypt reales (cost 10, $2a$) de las cuentas
--     demo documentadas en docs/05 §1. Ni texto plano ni en comentarios.
-- Todos los teléfonos, DNIs, CBU/alias y claves son ficticios.
-- =====================================================================

-- ---------------------------------------------------------------------
-- Owner de la plataforma (credencial demo: docs/05 §1).
-- ---------------------------------------------------------------------
INSERT INTO owners (id, nombre, email, password_hash, rol) VALUES
    ('00000000-0000-0000-0000-000000000001', 'Martín Valenzuela', 'owner@milo.app',
     '$2a$10$lhRwOQncr1ULJvlorOoKCed2zK.DS6ynwq8/8UfQj6wcOIlAdmYSG', 'OWNER');

-- ---------------------------------------------------------------------
-- Negocios. cbu_alias guarda el alias (ver nota en el reporte: docs/05
-- informa alias + CBU y el esquema tiene una sola columna).
-- ---------------------------------------------------------------------
INSERT INTO negocios (id, nombre, rubro, descripcion, direccion_local, telefono, email,
                      cantidad_empleados, duracion_definida_por_admin, estado, motivo_suspension,
                      cbu_alias, mp_public_key, created_at) VALUES
    ('10000000-0000-0000-0000-000000000001', 'Estudio Estético Belgrano',
     'Estética y Cuidado Personal',
     'Tratamientos faciales, manicuría y mirada en el corazón de Belgrano.',
     'Av. Cabildo 2140, Piso 2, CABA, Argentina', '+54 11 4780-2140',
     'contacto@esteticabelgrano.com.ar', 3, true, 'HABILITADO', NULL,
     'ESTETICA.BELGRANO.MP', 'TEST-0000-esteticabelgrano-public-key', now() - interval '90 days'),
    ('10000000-0000-0000-0000-000000000002', 'Barbería & Club Norte',
     'Barbería y Peluquería Masculina',
     'Cortes clásicos, fades y barba en Palermo.',
     'Calle Gorriti 4520, Palermo, CABA, Argentina', '+54 11 4831-4520',
     'contacto@barberianorte.com.ar', 2, false, 'HABILITADO', NULL,
     'BARBERIA.NORTE.ARS', 'TEST-0000-barberianorte-public-key', now() - interval '60 days'),
    ('10000000-0000-0000-0000-000000000003', 'Centro Kinésico Integral',
     'Kinesiología y Rehabilitación Física',
     'Rehabilitación física y kinesiología deportiva.',
     'Av. Santa Fe 3310, PB, CABA, Argentina', '+54 11 4822-3310',
     'contacto@kinesiocentro.com.ar', 1, true, 'DESHABILITADO',
     'Documentación comercial pendiente de verificación.',
     NULL, NULL, now() - interval '30 days');

-- ---------------------------------------------------------------------
-- Usuarios de negocio (ADMIN / EMPLEADO). Credenciales demo: docs/05 §1.
--   ADMIN    -> Lucía, Diego, Valeria
--   EMPLEADO -> Sofía, Camila, Lucas
-- Diego es ADMIN y también presta servicios (docs/01 §2.2).
-- ---------------------------------------------------------------------
INSERT INTO usuarios_negocio (id, negocio_id, nombre_completo, email, telefono, password_hash,
                              rol, especializacion, activo) VALUES
    ('20000000-0000-0000-0000-000000000001', '10000000-0000-0000-0000-000000000001',
     'Lucía Fernández', 'lucia@esteticabelgrano.com.ar', '+54 9 11 5000-0001',
     '$2a$10$nHpMXsdj1Oo2pL5oIkRp7ew5SOnbxKwUbzfrjtD6e77zS5SWlqnCK', 'ADMIN', NULL, true),
    ('20000000-0000-0000-0000-000000000002', '10000000-0000-0000-0000-000000000001',
     'Sofía Méndez', 'sofia@esteticabelgrano.com.ar', '+54 9 11 5000-0002',
     '$2a$10$2cwZDViaJEFfzI/.k5b0fO3lX887QBURp10fmVk2NkYM5ac4xBLT6', 'EMPLEADO',
     'Cosmiatría / Mirada y Cejas', true),
    ('20000000-0000-0000-0000-000000000003', '10000000-0000-0000-0000-000000000001',
     'Camila Rojas', 'camila@esteticabelgrano.com.ar', '+54 9 11 5000-0003',
     '$2a$10$XGmS8B.M1Y5dx6YXTN3DHeurx3HQtxiacTIwrH8Bs5zhswlgDw4u6', 'EMPLEADO',
     'Manicuría', true),
    ('20000000-0000-0000-0000-000000000004', '10000000-0000-0000-0000-000000000002',
     'Diego Pereyra', 'diego@barberianorte.com.ar', '+54 9 11 5000-0004',
     '$2a$10$ZobeENdAA8Q/xlg6Wq2WbOK2VRitEjzhQWAXStnoHqYSdCSkmZNvq', 'ADMIN',
     'Estilismo Urbano', true),
    ('20000000-0000-0000-0000-000000000005', '10000000-0000-0000-0000-000000000002',
     'Lucas Sosa', 'lucas@barberianorte.com.ar', '+54 9 11 5000-0005',
     '$2a$10$PyxraV6cNZfpL5bQZPtbdudDWbgYARPgf/26QL/5CkfXP5dsEM3/W', 'EMPLEADO',
     'Barbería Integral', true),
    ('20000000-0000-0000-0000-000000000006', '10000000-0000-0000-0000-000000000003',
     'Valeria Gómez', 'valeria@kinesiocentro.com.ar', '+54 9 11 5000-0006',
     '$2a$10$9Vt2cAhU9mrTXN3fflsyVO016fVa679SFdwMDgwNu1sew1RkcRHKK', 'ADMIN', NULL, true);

-- ---------------------------------------------------------------------
-- Clientes (globales). Credencial demo: docs/05 §1.
-- Consentimiento Ley 25.326 registrado al momento del alta.
-- María Florencia sin DNI para ejercitar el carácter opcional del campo.
-- ---------------------------------------------------------------------
INSERT INTO clientes (id, nombre_completo, telefono, email, dni, password_hash,
                      acepto_ley_25326, fecha_consentimiento, anonimizado, created_at) VALUES
    ('30000000-0000-0000-0000-000000000001', 'Juan Ignacio Pérez', '+54 9 11 6000-0001',
     'juan.perez@gmail.com', '30111222',
     '$2a$10$Wnw/KKaSLbGmNNI42QkjIe3s8awM9HN61lBczBGqaR08BW5H4Jsay',
     true, now() - interval '20 days', false, now() - interval '20 days'),
    ('30000000-0000-0000-0000-000000000002', 'María Florencia Díaz', '+54 9 11 6000-0002',
     'flor.diaz@hotmail.com', NULL,
     '$2a$10$58zZWb8rGZVSKwQ19zBcTuWA9YpgJ81golxkNphP74Yqiz9d7LlvS',
     true, now() - interval '15 days', false, now() - interval '15 days'),
    ('30000000-0000-0000-0000-000000000003', 'Tomás Gutiérrez', '+54 9 11 6000-0003',
     'tomas.g@yahoo.com.ar', '35444555',
     '$2a$10$pRs0wTLwUUvfnWheh2P/y./CnqMoV.wjwQB2Q3oGU2IBfanoubfiu',
     true, now() - interval '10 days', false, now() - interval '10 days');

-- ---------------------------------------------------------------------
-- Servicios (SRV-01 .. SRV-05 de docs/05; el código SRV-xx no tiene
-- columna propia, se refleja en el sufijo del UUID).
-- Negocio 1: duración fija por Admin. Negocio 2: flexible (duracion NULL).
-- ---------------------------------------------------------------------
INSERT INTO servicios (id, negocio_id, nombre, descripcion, especializacion, monto_ars,
                       duracion_minutos, activo) VALUES
    ('40000000-0000-0000-0000-000000000001', '10000000-0000-0000-0000-000000000001',
     'Limpieza Facial Profunda', 'Higiene facial profunda con extracción y máscara.',
     'Cosmiatría', 28500.00, 60, true),
    ('40000000-0000-0000-0000-000000000002', '10000000-0000-0000-0000-000000000001',
     'Manicuría Semipermanente', 'Esmaltado semipermanente con preparación de uñas.',
     'Manicuría', 18000.00, 45, true),
    ('40000000-0000-0000-0000-000000000003', '10000000-0000-0000-0000-000000000001',
     'Lifting de Pestañas', 'Curvado y nutrición de pestañas naturales.',
     'Mirada y Cejas', 22000.00, 50, true),
    ('40000000-0000-0000-0000-000000000004', '10000000-0000-0000-0000-000000000002',
     'Corte Clásico + Barba', 'Corte a tijera/máquina y perfilado de barba (45-60 min).',
     'Barbería Integral', 16500.00, NULL, true),
    ('40000000-0000-0000-0000-000000000005', '10000000-0000-0000-0000-000000000002',
     'Corte Degradé (Fade)', 'Degradé a máquina con terminación urbana (30-45 min).',
     'Estilismo Urbano', 12000.00, NULL, true);

-- ---------------------------------------------------------------------
-- Agendas de empleados (dia_semana ISO: 1 = lunes ... 7 = domingo).
-- UUID determinista: 50000000-0000-0000-0000-00000000EEDD (EE = sufijo del empleado, DD = día).
--   Sofía  (N1, fija Admin): lun-vie 09:00-18:00 + sáb 09:00-13:00, buffer 10.
--   Camila (N1, fija Admin): lun-sáb 10:00-19:00, buffer 15.
--   Lucas  (N2, flexible):   mar-sáb 10:00-20:00, SRV-04 en 50 min, buffer 10.
--   Diego  (N2, flexible):   mar-sáb 11:00-20:00, SRV-05 en 40 min, buffer 5.
-- ---------------------------------------------------------------------
INSERT INTO agendas_empleado (id, negocio_id, empleado_id, servicio_id, dia_semana,
                              hora_inicio, hora_fin, intervalo_minutos,
                              duracion_personalizada_minutos)
SELECT ('50000000-0000-0000-0000-0000000002' || lpad(d::text, 2, '0'))::uuid,
       '10000000-0000-0000-0000-000000000001', '20000000-0000-0000-0000-000000000002', NULL,
       d, TIME '09:00', CASE WHEN d = 6 THEN TIME '13:00' ELSE TIME '18:00' END, 10, NULL
FROM generate_series(1, 6) AS d;

INSERT INTO agendas_empleado (id, negocio_id, empleado_id, servicio_id, dia_semana,
                              hora_inicio, hora_fin, intervalo_minutos,
                              duracion_personalizada_minutos)
SELECT ('50000000-0000-0000-0000-0000000003' || lpad(d::text, 2, '0'))::uuid,
       '10000000-0000-0000-0000-000000000001', '20000000-0000-0000-0000-000000000003', NULL,
       d, TIME '10:00', TIME '19:00', 15, NULL
FROM generate_series(1, 6) AS d;

INSERT INTO agendas_empleado (id, negocio_id, empleado_id, servicio_id, dia_semana,
                              hora_inicio, hora_fin, intervalo_minutos,
                              duracion_personalizada_minutos)
SELECT ('50000000-0000-0000-0000-0000000005' || lpad(d::text, 2, '0'))::uuid,
       '10000000-0000-0000-0000-000000000002', '20000000-0000-0000-0000-000000000005',
       '40000000-0000-0000-0000-000000000004',
       d, TIME '10:00', TIME '20:00', 10, 50
FROM generate_series(2, 6) AS d;

INSERT INTO agendas_empleado (id, negocio_id, empleado_id, servicio_id, dia_semana,
                              hora_inicio, hora_fin, intervalo_minutos,
                              duracion_personalizada_minutos)
SELECT ('50000000-0000-0000-0000-0000000004' || lpad(d::text, 2, '0'))::uuid,
       '10000000-0000-0000-0000-000000000002', '20000000-0000-0000-0000-000000000004',
       '40000000-0000-0000-0000-000000000005',
       d, TIME '11:00', TIME '20:00', 5, 40
FROM generate_series(2, 6) AS d;

-- ---------------------------------------------------------------------
-- Turnos TRN-101 .. TRN-105.
-- "ahora" = hora local de Argentina (independiente del TimeZone de la sesión).
-- Empleados distintos o días distintos: ningún solapamiento por empleado.
-- ---------------------------------------------------------------------

-- TRN-101: Juan con Sofía, Limpieza Facial (60 min), mañana 10:00-11:00, CONFIRMADO, MP.
INSERT INTO turnos (id, codigo_reserva, negocio_id, cliente_id, empleado_id, servicio_id,
                    fecha, hora_inicio, hora_fin, lugar, estado, monto_ars, metodo_pago,
                    comprobante_url, bloqueo_expira_en, motivo_cancelacion, cancelado_por,
                    reembolsado, created_at)
SELECT '60000000-0000-0000-0000-000000000101', 'TRN-101',
       '10000000-0000-0000-0000-000000000001', '30000000-0000-0000-0000-000000000001',
       '20000000-0000-0000-0000-000000000002', '40000000-0000-0000-0000-000000000001',
       r.ahora::date + 1, TIME '10:00', TIME '11:00',
       'Av. Cabildo 2140, Piso 2, CABA, Argentina', 'CONFIRMADO', 28500.00, 'MERCADO_PAGO',
       NULL, now() - interval '2 days' + interval '15 minutes', NULL, NULL,
       false, now() - interval '2 days'
FROM (SELECT now() AT TIME ZONE 'America/Argentina/Buenos_Aires' AS ahora) r;

-- TRN-102: Flor con Camila, Manicuría (45 min), HOY, EN_CURSO, Transferencia.
--   Inicio = comienzo de la hora local actual (siempre <= ahora), acotado a
--   23:00 para que hora_fin (inicio + 45 min) nunca cruce la medianoche.
INSERT INTO turnos (id, codigo_reserva, negocio_id, cliente_id, empleado_id, servicio_id,
                    fecha, hora_inicio, hora_fin, lugar, estado, monto_ars, metodo_pago,
                    comprobante_url, bloqueo_expira_en, motivo_cancelacion, cancelado_por,
                    reembolsado, created_at)
SELECT '60000000-0000-0000-0000-000000000102', 'TRN-102',
       '10000000-0000-0000-0000-000000000001', '30000000-0000-0000-0000-000000000002',
       '20000000-0000-0000-0000-000000000003', '40000000-0000-0000-0000-000000000002',
       r.ahora::date,
       LEAST(date_trunc('hour', r.ahora)::time, TIME '23:00'),
       LEAST(date_trunc('hour', r.ahora)::time, TIME '23:00') + interval '45 minutes',
       'Av. Cabildo 2140, Piso 2, CABA, Argentina', 'EN_CURSO', 18000.00, 'TRANSFERENCIA',
       'simulado://comprobantes/TRN-102.pdf',
       now() - interval '1 day' + interval '15 minutes', NULL, NULL,
       false, now() - interval '1 day'
FROM (SELECT now() AT TIME ZONE 'America/Argentina/Buenos_Aires' AS ahora) r;

-- TRN-103: Tomás con Sofía, Lifting (50 min), ayer 16:00-16:50, FINALIZADO, MP.
INSERT INTO turnos (id, codigo_reserva, negocio_id, cliente_id, empleado_id, servicio_id,
                    fecha, hora_inicio, hora_fin, lugar, estado, monto_ars, metodo_pago,
                    comprobante_url, bloqueo_expira_en, motivo_cancelacion, cancelado_por,
                    reembolsado, created_at)
SELECT '60000000-0000-0000-0000-000000000103', 'TRN-103',
       '10000000-0000-0000-0000-000000000001', '30000000-0000-0000-0000-000000000003',
       '20000000-0000-0000-0000-000000000002', '40000000-0000-0000-0000-000000000003',
       r.ahora::date - 1, TIME '16:00', TIME '16:50',
       'Av. Cabildo 2140, Piso 2, CABA, Argentina', 'FINALIZADO', 22000.00, 'MERCADO_PAGO',
       NULL, now() - interval '4 days' + interval '15 minutes', NULL, NULL,
       false, now() - interval '4 days'
FROM (SELECT now() AT TIME ZONE 'America/Argentina/Buenos_Aires' AS ahora) r;

-- TRN-104: Juan con Lucas, Corte Clásico + Barba (50 min personalizados), CONFIRMADO, MP.
--   Doc 05: "en 48 hs, 11:00 hs". Se fija en hoy + 3 días a las 11:00-11:50
--   (horario de local) para que, migre a la hora que migre, falten siempre
--   >= 59 h: el turno es reprogramable. El recordatorio de 48 hs se prueba con
--   el disparo manual "Simular disparo recordatorio 48 hs" (doc 03).
INSERT INTO turnos (id, codigo_reserva, negocio_id, cliente_id, empleado_id, servicio_id,
                    fecha, hora_inicio, hora_fin, lugar, estado, monto_ars, metodo_pago,
                    comprobante_url, bloqueo_expira_en, motivo_cancelacion, cancelado_por,
                    reembolsado, created_at)
SELECT '60000000-0000-0000-0000-000000000104', 'TRN-104',
       '10000000-0000-0000-0000-000000000002', '30000000-0000-0000-0000-000000000001',
       '20000000-0000-0000-0000-000000000005', '40000000-0000-0000-0000-000000000004',
       r.ahora::date + 3, TIME '11:00', TIME '11:50',
       'Calle Gorriti 4520, Palermo, CABA, Argentina', 'CONFIRMADO', 16500.00, 'MERCADO_PAGO',
       NULL, now() - interval '1 day' + interval '15 minutes', NULL, NULL,
       false, now() - interval '1 day'
FROM (SELECT now() AT TIME ZONE 'America/Argentina/Buenos_Aires' AS ahora) r;

-- TRN-105: Tomás con Diego, Corte Degradé (40 min personalizados), hace 3 días
--   18:00-18:40, CANCELADO por el CLIENTE: sin devolución (reembolsado = false).
INSERT INTO turnos (id, codigo_reserva, negocio_id, cliente_id, empleado_id, servicio_id,
                    fecha, hora_inicio, hora_fin, lugar, estado, monto_ars, metodo_pago,
                    comprobante_url, bloqueo_expira_en, motivo_cancelacion, cancelado_por,
                    reembolsado, created_at)
SELECT '60000000-0000-0000-0000-000000000105', 'TRN-105',
       '10000000-0000-0000-0000-000000000002', '30000000-0000-0000-0000-000000000003',
       '20000000-0000-0000-0000-000000000004', '40000000-0000-0000-0000-000000000005',
       r.ahora::date - 3, TIME '18:00', TIME '18:40',
       'Calle Gorriti 4520, Palermo, CABA, Argentina', 'CANCELADO', 12000.00, 'MERCADO_PAGO',
       NULL, now() - interval '6 days' + interval '15 minutes',
       'Cancelación definitiva del cliente sin reprogramar. Importe retenido según política de no devolución.',
       'CLIENTE', false, now() - interval '6 days'
FROM (SELECT now() AT TIME ZONE 'America/Argentina/Buenos_Aires' AS ahora) r;

-- ---------------------------------------------------------------------
-- Cartera cliente_negocio: un vínculo por cada par (cliente, negocio) con
-- al menos un turno que llegó a confirmarse (todos los del seed lo hicieron,
-- incluido TRN-105, que se pagó antes de que el cliente lo cancelara).
-- primer_turno_at = momento de confirmación del primer turno (alta + 5 min).
--   Juan-Belgrano (TRN-101), Juan-Barbería (TRN-104), Flor-Belgrano (TRN-102),
--   Tomás-Belgrano (TRN-103), Tomás-Barbería (TRN-105).
-- ---------------------------------------------------------------------
INSERT INTO cliente_negocio (cliente_id, negocio_id, notas_internas, primer_turno_at)
SELECT t.cliente_id, t.negocio_id, NULL, min(t.created_at) + interval '5 minutes'
FROM turnos t
WHERE t.codigo_reserva IN ('TRN-101', 'TRN-102', 'TRN-103', 'TRN-104', 'TRN-105')
GROUP BY t.cliente_id, t.negocio_id;
