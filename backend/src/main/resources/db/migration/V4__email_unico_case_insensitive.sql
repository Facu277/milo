-- =============================================================================
-- V4: unicidad de email case-insensitive en owners, usuarios_negocio y clientes
-- =============================================================================
-- Motivo: las UNIQUE(email) de V1 distinguen mayúsculas ("Ana@x.com" y
-- "ana@x.com" serían dos cuentas). La aplicación normaliza (EmailNormalizer:
-- trim + toLowerCase) y busca con *IgnoreCase, así que la regla real es
-- "email único sin distinguir mayúsculas": la garantizamos en la base.
--
-- Se reemplazan las constraints UNIQUE(email) por índices únicos sobre
-- lower(email) en vez de sumarlos: mantener ambos duplicaría índices sin
-- aportar nada (la unicidad sobre lower(email) implica la de email).
-- Ninguna entidad JPA depende de los nombres de constraint; @Column(unique=true)
-- solo afecta la generación de DDL, que acá no se usa (ddl-auto=validate).
--
-- Precondición verificada antes de crear esta migración: todos los emails
-- existentes ya están en minúsculas y no hay duplicados por lower(email).
-- Solo esquema (sin datos): aplica igual sobre la base vacía de producción
-- (V1 -> V3 -> V4) y sobre el seed de dev/test (V1 -> V2 -> V3 -> V3.1 -> V4).
-- =============================================================================

-- owners -----------------------------------------------------------------------
ALTER TABLE owners DROP CONSTRAINT uk_owners_email;
CREATE UNIQUE INDEX uk_owners_email_lower ON owners (lower(email));

-- usuarios_negocio (email global: el login todavía no conoce el tenant) --------
ALTER TABLE usuarios_negocio DROP CONSTRAINT uk_usuarios_negocio_email;
CREATE UNIQUE INDEX uk_usuarios_negocio_email_lower ON usuarios_negocio (lower(email));

-- clientes (globales; incluye anonimizados, cuyo email reemplazado debe seguir
-- siendo único) -------------------------------------------------------------------
ALTER TABLE clientes DROP CONSTRAINT uk_clientes_email;
CREATE UNIQUE INDEX uk_clientes_email_lower ON clientes (lower(email));
