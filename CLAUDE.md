# CLAUDE.md — MILO (Sistema de Gestión y Servicios SaaS)

Este archivo define el contexto maestro, la arquitectura tecnológica, las reglas de negocio y el flujo obligatorio de desarrollo para **Claude Code** en el proyecto educativo / MVP **Milo**.

---

## 1. Resumen del Proyecto

**Milo** es una plataforma **SaaS multi-empresa (multi-tenant)** para la gestión integral de servicios presenciales en local, reservas online con cobro anticipado, gestión de equipos y analítica de negocio.

* **Alcance:** MVP / Proyecto Educativo (simulación interactiva de pasarela de pagos Mercado Pago, transferencias con comprobante y bandeja de emails enviados).
* **Moneda Oficial:** Peso Argentino (`ARS $` — formato `$ 15.000,00`).
* **Modalidad de Atención:** 100% presencial en el local físico del negocio (no existen visitas a domicilio).
* **Cumplimiento Legal:** Ley Nacional N.º 25.326 de Protección de Datos Personales (República Argentina).

---

## 2. Stack Tecnológico (Versiones Estables)

### Backend (Prioridad 1 — Desarrollo + Testing Obligatorio)
* **Lenguaje:** Java 21 LTS (compatible con mínimo Java 17)
* **Framework:** Spring Boot `4.2.0` (Spring Framework `7.1.x`)
* **Gestor de Dependencias y Build:** Apache Maven `3.10.3`
* **Persistencia y Migraciones:** Spring Data JPA + Hibernate + Flyway
* **Base de Datos:** PostgreSQL `19.0`
* **Seguridad:** Spring Security + JWT (stateless) + BCrypt
* **Testing Unitario y Mocking:** JUnit 5 (Jupiter) + Mockito (`@ExtendWith(MockitoExtension.class)`, `@Mock`, `@InjectMocks`) + `spring-boot-starter-test` + JaCoCo (cobertura mínima objetivo ≥ 80% en capa `service`).

### Frontend (Prioridad 2 — Paso Último, Bloqueado hasta Validar Backend)
* **Librería UI:** React `19.3.0` + TypeScript + Vite
* **Estilos e Iconografía:** Tailwind CSS + Lucide React (siguiendo la paleta oficial de Milo)
* **Enrutamiento y Estado:** React Router + TanStack Query + Axios

---

## 3. Regla Crítica de Orden de Ejecución (Backend-First Gate)

**ESTRICTAMENTE OBLIGATORIO:**
1. **NO iniciar ni generar código del Frontend (`frontend/`)** hasta que el Backend (`backend/`) esté completamente implementado, compilando sin errores y con **toda la suite de tests unitarios (JUnit 5 + Mockito) ejecutada y aprobada al 100%** mediante `mvn test`.
2. Cada servicio de negocio (`AuthService`, `OwnerService`, `NegocioService`, `ServicioService`, `EmpleadoService`, `AgendaService`, `CarteraClienteService`, `TurnoService`, `PagoSimuladoService`, `CancelacionService`, `NotificacionSimuladaService`, `MetricasAdminService`, `PrivacidadArcoService`) debe contar con sus pruebas unitarias en `src/test/java/...` cubriendo casos felices, excepciones de negocio y reglas de borde (bloqueo de 15 min, regla de 48 hs, reembolso por emergencia del empleado, aislamiento multi-tenant).

---

## 4. Estructura Esperada del Repositorio

```text
Milo/                         # Raíz del repositorio git
├── CLAUDE.md
├── README.md
├── .gitignore / .gitattributes
├── .env.example              # Plantilla de variables (el .env real NO se commitea)
├── docker-compose.yml        # PostgreSQL 19.0 (postgres:19-alpine)
├── docs/
│   ├── 01_especificacion_negocio_y_roles.md
│   ├── 02_modelo_datos_y_flujo_turnos.md
│   ├── 03_pagos_cancelaciones_y_notificaciones.md
│   ├── 04_marco_legal_argentina_ley_25326.md
│   ├── 05_datos_ficticios_y_simulacion_mvp.md
│   ├── 06_arquitectura_tecnica_y_plan_ejecucion.md
│   └── 07_accesibilidad_frontend.md
├── backend/                  # Fase 1: Spring Boot 4.2.0 + Maven 3.10.3 + PostgreSQL 19.0
│   ├── pom.xml
│   └── src/
│       ├── main/java/com/milo/...
│       ├── main/resources/db/migration/   # Esquema (todos los perfiles)
│       ├── main/resources/db/seed-dev/    # Seed ficticio: solo perfiles dev y test
│       └── test/java/com/milo/...   # JUnit 5 + Mockito
└── frontend/                 # Fase 2 (Último paso): React 19.3.0 + Vite + Tailwind
```

---

## 5. Convenciones de Arquitectura y Código

* **Aislamiento Multi-Tenant:** Toda entidad operativa (`Servicio`, `Empleado`, `AgendaEmpleado`, `Turno`, `NotificacionSimulada`) lleva `negocio_id NOT NULL`. Ningún `ADMIN` ni `EMPLEADO` puede consultar o modificar registros fuera de su `negocio_id`.
* **Cartera de Clientes por Negocio:** `Cliente` es global (una cuenta sirve para varios negocios), pero su visibilidad se resuelve mediante la tabla `cliente_negocio` (`cliente_id`, `negocio_id`, `notas_internas`, `primer_turno_at`). Un `ADMIN` solo ve clientes vinculados a su negocio; el vínculo se crea al confirmarse el primer turno del cliente en ese negocio.
* **Separación de Servicios:** `PagoSimuladoService` gestiona la acreditación (`PENDIENTE_PAGO → CONFIRMADO`); `CancelacionService` gestiona reprogramaciones, cancelaciones, regla de 48 hs y reembolsos.
* **Sin Estado `Pendiente a Confirmar`:** Una vez acreditado el pago (Mercado Pago simulado o comprobante de transferencia), el turno pasa directamente de `PENDIENTE_PAGO` a `CONFIRMADO`.
* **Estados Válidos del Turno:** `PENDIENTE_PAGO`, `CONFIRMADO`, `EN_CURSO`, `FINALIZADO`, `REPROGRAMADO`, `CANCELADO`.
* **Bloqueo Temporal:** Al iniciar checkout se bloquea el slot por `15 minutos` (`bloqueo_expira_en`). Un scheduler (`@Scheduled`) libera automáticamente los turnos vencidos no abonados.
* **Horas en consultas JPQL:** no bindear parámetros `LocalTime` en JPQL/SQL. Con la JVM en UTC (contenedores) y `hibernate.jdbc.time_zone` en Argentina, Hibernate los corre 3 hs. Comparar horas en Java con los valores leídos de la entidad (ver `ServidorEnUtcIT`).
* **Regla de Duración Dual:** Si `negocio.duracionDefinidaPorAdmin == true`, se usa `servicio.duracionMinutos`; si es `false`, se usa `agendaEmpleado.duracionPersonalizadaMinutos`.
* **Identidad Visual (Tailwind / CSS):**
  * Primario: `#1E293B` (Slate 800)
  * Acento Principal: `#10B981` (Emerald 500)
  * Acento Secundario: `#0EA5E9` (Sky 500)
  * Advertencia: `#F59E0B` (Amber 500)
  * Peligro / Cancelación: `#EF4444` (Red 500)
  * Fondo Base: `#F8FAFC`

---

## 6. Comandos de Referencia

```bash
# Backend — Compilar y ejecutar todos los tests unitarios con Mockito
cd backend && mvn clean test

# Backend — Levantar servidor Spring Boot (perfil dev con PostgreSQL 19)
cd backend && mvn spring-boot:run

# Frontend — Instalar y levantar entorno React 19.3 (solo tras aprobar backend)
cd frontend && npm install && npm run dev
```

---

## 7. Documentación Detallada (`docs/`)

Consultar siempre los documentos en `docs/` antes de implementar cada módulo:
* `docs/01_especificacion_negocio_y_roles.md`: Roles (`OWNER`, `ADMIN`, `EMPLEADO`, `CLIENTE`), permisos y KPIs.
* `docs/02_modelo_datos_y_flujo_turnos.md`: Esquema relacional PostgreSQL, bloqueo de 15 min y máquina de estados.
* `docs/03_pagos_cancelaciones_y_notificaciones.md`: Pagos simulados, política de 48 hs y bandeja de emails simulados.
* `docs/04_marco_legal_argentina_ley_25326.md`: Consentimiento expreso, derechos ARCO y cláusula AAIP.
* `docs/05_datos_ficticios_y_simulacion_mvp.md`: Seed de datos ficticios (Flyway en `db/seed-dev`, solo perfiles dev/test; producción corre con `SPRING_PROFILES_ACTIVE=prod` sin seed) y casos de prueba.
* `docs/06_arquitectura_tecnica_y_plan_ejecucion.md`: Capas Spring Boot, plan de testing con Mockito y checklist de integración React.
* `docs/07_accesibilidad_frontend.md`: Auditoría automática (axe-core), correcciones de accesibilidad, contraste de la paleta y checklist manual con NVDA.

---

## 8. Flujo Git y Versionado

* **Ramas:**
  * `main`: solo versiones estables y etiquetadas. Nunca se commitea directo.
  * `develop`: integración. Toda rama de trabajo nace de aquí y vuelve aquí.
  * `feature/<modulo>`: una por módulo (ej. `feature/turnos-bloqueo-15min`).
  * `fix/<descripcion>`: correcciones.
* **Commits:** Conventional Commits en español: `feat(turnos): ...`, `test(pagos): ...`, `fix(...)`, `docs: ...`, `chore: ...`, `refactor: ...`.
* **Gate:** antes de mergear a `develop` o `main`, `cd backend && mvn clean test` debe pasar al 100%.
* **Merges:** `git merge --no-ff` para conservar la historia de cada feature.
* **Tags SemVer en `main`:**
  * `v0.1.0` Infraestructura (Docker, Maven, Flyway V1/V2)
  * `v0.2.0` Seguridad JWT y roles
  * `v0.3.0` Owner, Negocios, Servicios y Agendas
  * `v0.4.0` Turnos, Pagos, Cancelaciones y Notificaciones
  * `v0.5.0` Privacidad ARCO
  * `v0.9.0` Backend completo con suite al 100% → **habilita el Frontend**
  * `v1.0.0` Frontend React completo (MVP)
* **Nunca commitear:** `.env`, secretos JWT reales, `target/`, `node_modules/`.
