-- =====================================================================
-- V1__init_schema.sql
-- Esquema inicial de Milo (PostgreSQL 19). Fuente de verdad: docs/02.
-- Convenciones:
--   * PKs UUID con gen_random_uuid().
--   * Enums como VARCHAR + CHECK (mapeados con @Enumerated(EnumType.STRING)).
--   * Montos en ARS como NUMERIC(12,2).
--   * Timestamps como TIMESTAMPTZ.
--   * Toda tabla operativa lleva negocio_id NOT NULL (multi-tenant) e índice.
--   * Sin ON DELETE CASCADE: se preservan los registros contables (Ley 25.326,
--     la supresión de clientes se hace por anonimización, no por DELETE).
-- =====================================================================

-- ---------------------------------------------------------------------
-- Extensiones
--   btree_gist: permite combinar igualdad sobre UUID (empleado_id) con
--   solapamiento de rangos (&&) en la exclusion constraint de turnos.
-- ---------------------------------------------------------------------
CREATE EXTENSION IF NOT EXISTS btree_gist;

-- ---------------------------------------------------------------------
-- owners: usuario de nivel plataforma (super admin del SaaS).
-- ---------------------------------------------------------------------
CREATE TABLE owners (
    id            UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    nombre        VARCHAR(150) NOT NULL,
    email         VARCHAR(255) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    rol           VARCHAR(20)  NOT NULL DEFAULT 'OWNER',
    CONSTRAINT uk_owners_email UNIQUE (email),
    CONSTRAINT ck_owners_rol CHECK (rol = 'OWNER')
);

-- ---------------------------------------------------------------------
-- negocios: entidad raíz multi-tenant.
-- ---------------------------------------------------------------------
CREATE TABLE negocios (
    id                          UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    nombre                      VARCHAR(150) NOT NULL,
    rubro                       VARCHAR(150) NOT NULL,
    descripcion                 TEXT,
    direccion_local             VARCHAR(255) NOT NULL,
    telefono                    VARCHAR(30),
    email                       VARCHAR(255),
    cantidad_empleados          INTEGER      NOT NULL DEFAULT 1,
    duracion_definida_por_admin BOOLEAN      NOT NULL DEFAULT true,
    estado                      VARCHAR(20)  NOT NULL DEFAULT 'HABILITADO',
    motivo_suspension           TEXT,
    cbu_alias                   VARCHAR(100),
    mp_public_key               VARCHAR(255),
    created_at                  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ck_negocios_estado CHECK (estado IN ('HABILITADO', 'DESHABILITADO')),
    CONSTRAINT ck_negocios_cantidad_empleados CHECK (cantidad_empleados >= 1),
    -- El Owner deshabilita "con registro de motivo" (docs/01 §2.1).
    CONSTRAINT ck_negocios_motivo_suspension CHECK (
        estado <> 'DESHABILITADO'
        OR (motivo_suspension IS NOT NULL AND btrim(motivo_suspension) <> '')
    )
);

-- ---------------------------------------------------------------------
-- servicios: catálogo por negocio.
--   La obligatoriedad de duracion_minutos cuando
--   negocios.duracion_definida_por_admin = true es cross-table: se valida
--   en ServicioService.
-- ---------------------------------------------------------------------
CREATE TABLE servicios (
    id               UUID          PRIMARY KEY DEFAULT gen_random_uuid(),
    negocio_id       UUID          NOT NULL REFERENCES negocios (id),
    nombre           VARCHAR(150)  NOT NULL,
    descripcion      TEXT,
    especializacion  VARCHAR(150),
    monto_ars        NUMERIC(12,2) NOT NULL,
    duracion_minutos INTEGER,
    activo           BOOLEAN       NOT NULL DEFAULT true,
    CONSTRAINT ck_servicios_monto CHECK (monto_ars >= 0),
    CONSTRAINT ck_servicios_duracion CHECK (duracion_minutos IS NULL OR duracion_minutos > 0),
    -- Clave candidata para FKs compuestas (id, negocio_id) que garantizan
    -- a nivel motor que un turno/agenda no mezcle servicios de otro tenant.
    CONSTRAINT uk_servicios_id_negocio UNIQUE (id, negocio_id)
);

CREATE INDEX idx_servicios_negocio ON servicios (negocio_id);

-- ---------------------------------------------------------------------
-- usuarios_negocio: ADMIN y EMPLEADO de un negocio.
-- ---------------------------------------------------------------------
CREATE TABLE usuarios_negocio (
    id              UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    negocio_id      UUID         NOT NULL REFERENCES negocios (id),
    nombre_completo VARCHAR(150) NOT NULL,
    email           VARCHAR(255) NOT NULL,
    telefono        VARCHAR(30),
    password_hash   VARCHAR(100) NOT NULL,
    rol             VARCHAR(20)  NOT NULL,
    especializacion VARCHAR(150),
    activo          BOOLEAN      NOT NULL DEFAULT true,
    CONSTRAINT uk_usuarios_negocio_email UNIQUE (email),
    CONSTRAINT ck_usuarios_negocio_rol CHECK (rol IN ('ADMIN', 'EMPLEADO')),
    CONSTRAINT uk_usuarios_negocio_id_negocio UNIQUE (id, negocio_id)
);

CREATE INDEX idx_usuarios_negocio_negocio ON usuarios_negocio (negocio_id);

-- ---------------------------------------------------------------------
-- agendas_empleado: franjas laborales por día de semana.
--   dia_semana sigue ISO-8601 (1 = lunes ... 7 = domingo), igual que
--   java.time.DayOfWeek#getValue().
--   servicio_id NULL = franja válida para todos los servicios del empleado.
--   FKs compuestas: el negocio_id de la agenda debe coincidir con el del
--   empleado y (si existe) con el del servicio.
-- ---------------------------------------------------------------------
CREATE TABLE agendas_empleado (
    id                             UUID    PRIMARY KEY DEFAULT gen_random_uuid(),
    negocio_id                     UUID    NOT NULL REFERENCES negocios (id),
    empleado_id                    UUID    NOT NULL,
    servicio_id                    UUID,
    dia_semana                     INTEGER NOT NULL,
    hora_inicio                    TIME    NOT NULL,
    hora_fin                       TIME    NOT NULL,
    intervalo_minutos              INTEGER NOT NULL DEFAULT 0,
    duracion_personalizada_minutos INTEGER,
    CONSTRAINT fk_agendas_empleado_empleado FOREIGN KEY (empleado_id, negocio_id)
        REFERENCES usuarios_negocio (id, negocio_id),
    CONSTRAINT fk_agendas_empleado_servicio FOREIGN KEY (servicio_id, negocio_id)
        REFERENCES servicios (id, negocio_id),
    CONSTRAINT ck_agendas_empleado_dia CHECK (dia_semana BETWEEN 1 AND 7),
    CONSTRAINT ck_agendas_empleado_horario CHECK (hora_fin > hora_inicio),
    CONSTRAINT ck_agendas_empleado_intervalo CHECK (intervalo_minutos >= 0),
    CONSTRAINT ck_agendas_empleado_duracion CHECK (
        duracion_personalizada_minutos IS NULL OR duracion_personalizada_minutos > 0
    )
);

CREATE INDEX idx_agendas_empleado_negocio ON agendas_empleado (negocio_id);
CREATE INDEX idx_agendas_empleado_empleado_dia ON agendas_empleado (empleado_id, dia_semana);

-- ---------------------------------------------------------------------
-- clientes: entidad GLOBAL (sin negocio_id). Ley 25.326:
--   * consentimiento expreso obligatorio (acepto_ley_25326 = true),
--   * fecha_consentimiento obligatoria,
--   * dni opcional (minimización de datos),
--   * anonimizado para la supresión ARCO irreversible.
-- ---------------------------------------------------------------------
CREATE TABLE clientes (
    id                   UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    nombre_completo      VARCHAR(150) NOT NULL,
    telefono             VARCHAR(30)  NOT NULL,
    email                VARCHAR(255) NOT NULL,
    dni                  VARCHAR(20),
    password_hash        VARCHAR(100) NOT NULL,
    acepto_ley_25326     BOOLEAN      NOT NULL,
    fecha_consentimiento TIMESTAMPTZ  NOT NULL,
    anonimizado          BOOLEAN      NOT NULL DEFAULT false,
    created_at           TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uk_clientes_email UNIQUE (email),
    CONSTRAINT ck_clientes_consentimiento CHECK (acepto_ley_25326 = true)
);

-- ---------------------------------------------------------------------
-- cliente_negocio: cartera de clientes por negocio (Ley 25.326 arts. 4 y 10).
--   Se crea al confirmarse el primer turno del cliente en ese negocio.
-- ---------------------------------------------------------------------
CREATE TABLE cliente_negocio (
    cliente_id      UUID        NOT NULL REFERENCES clientes (id),
    negocio_id      UUID        NOT NULL REFERENCES negocios (id),
    notas_internas  TEXT,
    primer_turno_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT pk_cliente_negocio PRIMARY KEY (cliente_id, negocio_id)
);

-- La PK cubre búsquedas por cliente_id; este índice cubre la cartera del ADMIN.
CREATE INDEX idx_cliente_negocio_negocio ON cliente_negocio (negocio_id);

-- ---------------------------------------------------------------------
-- turnos: reservas. lugar = copia de negocios.direccion_local.
-- ---------------------------------------------------------------------
CREATE TABLE turnos (
    id                 UUID          PRIMARY KEY DEFAULT gen_random_uuid(),
    codigo_reserva     VARCHAR(20)   NOT NULL,
    negocio_id         UUID          NOT NULL REFERENCES negocios (id),
    cliente_id         UUID          NOT NULL REFERENCES clientes (id),
    empleado_id        UUID          NOT NULL,
    servicio_id        UUID          NOT NULL,
    fecha              DATE          NOT NULL,
    hora_inicio        TIME          NOT NULL,
    hora_fin           TIME          NOT NULL,
    lugar              VARCHAR(255)  NOT NULL,
    estado             VARCHAR(20)   NOT NULL,
    monto_ars          NUMERIC(12,2) NOT NULL,
    metodo_pago        VARCHAR(20),
    comprobante_url    VARCHAR(500),
    bloqueo_expira_en  TIMESTAMPTZ,
    motivo_cancelacion TEXT,
    cancelado_por      VARCHAR(20),
    reembolsado        BOOLEAN       NOT NULL DEFAULT false,
    created_at         TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT uk_turnos_codigo_reserva UNIQUE (codigo_reserva),
    CONSTRAINT uk_turnos_id_negocio UNIQUE (id, negocio_id),
    -- Aislamiento multi-tenant a nivel motor: empleado y servicio del mismo negocio.
    CONSTRAINT fk_turnos_empleado FOREIGN KEY (empleado_id, negocio_id)
        REFERENCES usuarios_negocio (id, negocio_id),
    CONSTRAINT fk_turnos_servicio FOREIGN KEY (servicio_id, negocio_id)
        REFERENCES servicios (id, negocio_id),
    CONSTRAINT ck_turnos_estado CHECK (estado IN (
        'PENDIENTE_PAGO', 'CONFIRMADO', 'EN_CURSO', 'FINALIZADO', 'REPROGRAMADO', 'CANCELADO'
    )),
    CONSTRAINT ck_turnos_cancelado_por CHECK (
        cancelado_por IS NULL
        OR cancelado_por IN ('CLIENTE', 'EMPLEADO', 'ADMIN', 'SISTEMA_EXPIRACION')
    ),
    CONSTRAINT ck_turnos_metodo_pago CHECK (
        metodo_pago IS NULL OR metodo_pago IN ('MERCADO_PAGO', 'TRANSFERENCIA')
    ),
    CONSTRAINT ck_turnos_horario CHECK (hora_fin > hora_inicio),
    CONSTRAINT ck_turnos_monto CHECK (monto_ars >= 0),
    -- Cancelación por emergencia del empleado: motivo obligatorio (docs/03 §2).
    CONSTRAINT ck_turnos_motivo_empleado CHECK (
        cancelado_por IS DISTINCT FROM 'EMPLEADO'
        OR (motivo_cancelacion IS NOT NULL AND btrim(motivo_cancelacion) <> '')
    ),
    -- Todo turno CANCELADO registra obligatoriamente quién canceló (docs/02 §3).
    CONSTRAINT ck_turnos_cancelado_requiere_autor CHECK (
        estado <> 'CANCELADO' OR cancelado_por IS NOT NULL
    ),
    -- El bloqueo temporal de 15 min es obligatorio mientras está pendiente de pago.
    CONSTRAINT ck_turnos_bloqueo_pendiente CHECK (
        estado <> 'PENDIENTE_PAGO' OR bloqueo_expira_en IS NOT NULL
    ),
    -- Anti-solapamiento real de rangos para un mismo empleado: detecta
    -- solapamientos parciales (10:00-11:00 vs 10:30-11:30) que el índice
    -- único no ve. Rango semiabierto '[)': 10:00-11:00 y 11:00-12:00 son
    -- contiguos y válidos. No contempla intervalo_minutos (buffer): eso lo
    -- resuelve el cálculo de slots en TurnoService/AgendaService.
    CONSTRAINT ex_turnos_sin_solapamiento EXCLUDE USING gist (
        empleado_id WITH =,
        tsrange(fecha + hora_inicio, fecha + hora_fin, '[)') WITH &&
    ) WHERE (estado NOT IN ('CANCELADO', 'REPROGRAMADO'))
);

-- Índices multi-tenant y de consulta frecuente.
CREATE INDEX idx_turnos_negocio_fecha ON turnos (negocio_id, fecha);
CREATE INDEX idx_turnos_cliente ON turnos (cliente_id);
CREATE INDEX idx_turnos_empleado_fecha ON turnos (empleado_id, fecha);
CREATE INDEX idx_turnos_servicio ON turnos (servicio_id);

-- Anti-duplicación exacta (docs/02 §1): mismo empleado, fecha y hora de inicio
-- en turnos activos. Redundante con la exclusion constraint, pero se mantiene
-- por ser el requisito documentado y dar un error explícito y barato.
CREATE UNIQUE INDEX uk_turnos_slot_activo
    ON turnos (empleado_id, fecha, hora_inicio)
    WHERE estado NOT IN ('CANCELADO', 'REPROGRAMADO');

-- Scheduler de expiración (LiberacionBloqueosScheduler): turnos pendientes vencidos.
CREATE INDEX idx_turnos_bloqueo_pendiente
    ON turnos (bloqueo_expira_en)
    WHERE estado = 'PENDIENTE_PAGO';

-- ---------------------------------------------------------------------
-- notificaciones_simuladas: bandeja de emails simulados del MVP.
--   tipo_evento: los tres emails documentados en docs/03 §3. Nuevos tipos
--   requieren una nueva migración que amplíe el CHECK.
--   turno_id NULL = notificación no asociada a un turno.
-- ---------------------------------------------------------------------
CREATE TABLE notificaciones_simuladas (
    id                 UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    negocio_id         UUID         NOT NULL REFERENCES negocios (id),
    turno_id           UUID,
    destinatario_email VARCHAR(255) NOT NULL,
    tipo_evento        VARCHAR(40)  NOT NULL,
    asunto             VARCHAR(255) NOT NULL,
    cuerpo_html        TEXT         NOT NULL,
    acciones_json      JSONB,
    enviado_at         TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT fk_notificaciones_turno FOREIGN KEY (turno_id, negocio_id)
        REFERENCES turnos (id, negocio_id),
    CONSTRAINT ck_notificaciones_tipo_evento CHECK (tipo_evento IN (
        'CONFIRMACION_TURNO', 'RECORDATORIO_48HS', 'CANCELACION_EMPLEADO'
    ))
);

CREATE INDEX idx_notificaciones_negocio_enviado ON notificaciones_simuladas (negocio_id, enviado_at DESC);
CREATE INDEX idx_notificaciones_turno ON notificaciones_simuladas (turno_id);
