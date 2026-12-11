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
2. Cada servicio de negocio (`TurnoService`, `PagoService`, `CancelacionService`, `NegocioService`, `ServicioService`, `AgendaService`, `NotificacionSimuladaService`, `OwnerService`, `PrivacidadArcoService`) debe contar con sus pruebas unitarias en `src/test/java/...` cubriendo casos felices, excepciones de negocio y reglas de borde (bloqueo de 15 min, regla de 48 hs, reembolso por emergencia del empleado, aislamiento multi-tenant).

---

## 4. Estructura Esperada del Repositorio

```text
milo-saas/
├── CLAUDE.md
├── docs/
│   ├── 01_especificacion_negocio_y_roles.md
│   ├── 02_modelo_datos_y_flujo_turnos.md
│   ├── 03_pagos_cancelaciones_y_notificaciones.md
│   ├── 04_marco_legal_argentina_ley_25326.md
│   ├── 05_datos_ficticios_y_simulacion_mvp.md
│   └── 06_arquitectura_tecnica_y_plan_ejecucion.md
├── backend/                  # Fase 1: Spring Boot 4.2.0 + Maven 3.10.3 + PostgreSQL 19.0
│   ├── pom.xml
│   └── src/
│       ├── main/java/com/milo/...
│       ├── main/resources/db/migration/
│       └── test/java/com/milo/...   # JUnit 5 + Mockito
└── frontend/                 # Fase 2 (Último paso): React 19.3.0 + Vite + Tailwind
```

---

## 5. Convenciones de Arquitectura y Código

* **Aislamiento Multi-Tenant:** Toda entidad operativa (`Servicio`, `Empleado`, `AgendaEmpleado`, `Turno`, `NotificacionSimulada`) lleva `negocio_id`. Ningún `ADMIN` ni `EMPLEADO` puede consultar o modificar registros fuera de su `negocio_id`.
* **Sin Estado `Pendiente a Confirmar`:** Una vez acreditado el pago (Mercado Pago simulado o comprobante de transferencia), el turno pasa directamente de `PENDIENTE_PAGO` a `CONFIRMADO`.
* **Estados Válidos del Turno:** `PENDIENTE_PAGO`, `CONFIRMADO`, `EN_CURSO`, `FINALIZADO`, `REPROGRAMADO`, `CANCELADO`.
* **Bloqueo Temporal:** Al iniciar checkout se bloquea el slot por `15 minutos` (`bloqueo_expira_en`). Un scheduler (`@Scheduled`) libera automáticamente los turnos vencidos no abonados.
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
* `docs/05_datos_ficticios_y_simulacion_mvp.md`: Seed de datos ficticios (`DataInitializer` / Flyway seed) y casos de prueba.
* `docs/06_arquitectura_tecnica_y_plan_ejecucion.md`: Capas Spring Boot, plan de testing con Mockito y checklist de integración React.
