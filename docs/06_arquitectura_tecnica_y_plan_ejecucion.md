# 06. Arquitectura Técnica y Plan de Ejecución (Backend-First)

## 1. Versiones y Dependencias Exactas

### Backend (`backend/pom.xml`)
* **Java:** `21` (LTS)
* **Spring Boot Parent:** `4.2.0`
* **Apache Maven:** `3.10.3`
* **PostgreSQL Driver:** `org.postgresql:postgresql` (compatible con **PostgreSQL 19.0**)
* **Starters Principales:**
  * `spring-boot-starter-web`
  * `spring-boot-starter-data-jpa`
  * `spring-boot-starter-security`
  * `spring-boot-starter-validation`
  * `org.flywaydb:flyway-core` + `flyway-database-postgresql`
  * `io.jsonwebtoken:jjwt-api` / `jjwt-impl` / `jjwt-jackson`
  * `org.projectlombok:lombok`
* **Testing Unitario y Mocking:**
  * `spring-boot-starter-test` (incluye **JUnit 5 Jupiter**, **Mockito** y **AssertJ**)
  * `org.springframework.security:spring-security-test`
  * `org.jacoco:jacoco-maven-plugin` (reporte de cobertura en `mvn test`)

### Frontend (`frontend/package.json` — Ejecutar SOLO en Fase Final)
* **React:** `19.3.0` + `react-dom` `19.3.0`
* **Build Tool:** Vite + TypeScript
* **Estilos:** Tailwind CSS + `lucide-react`
* **Routing & HTTP:** `react-router-dom` + `axios` + `@tanstack/react-query`

---

## 2. Arquitectura en Capas del Backend (`com.milo`)

```text
com.milo
├── config/          # SecurityConfig, JwtFilter, CorsConfig, OpenApiConfig
├── domain/
│   ├── entity/      # Entidades JPA (Owner, Negocio, Servicio, UsuarioNegocio, AgendaEmpleado, EmpleadoServicio, Cliente, ClienteNegocio, Turno, NotificacionSimulada)
│   └── enums/       # RolSistema, EstadoNegocio, EstadoTurno, MetodoPago, TipoNotificacion
├── repository/      # Spring Data JPA Repositories con filtros por negocioId
├── dto/             # Records Java 21 para Request / Response con Bean Validation (@NotNull, @Email, @AssertTrue)
├── service/         # Lógica de negocio pura (objetivo principal de tests unitarios con Mockito)
│   ├── AuthService.java
│   ├── OwnerService.java
│   ├── NegocioService.java
│   ├── ServicioService.java
│   ├── AgendaService.java
│   ├── TurnoService.java
│   ├── PagoSimuladoService.java      # Acreditación MP / transferencia → CONFIRMADO
│   ├── CancelacionService.java       # Reprogramación, cancelación, regla 48 hs, reembolsos
│   ├── NotificacionSimuladaService.java
│   ├── MetricasAdminService.java
│   └── PrivacidadArcoService.java
├── scheduler/       # LiberacionBloqueosScheduler (cada 60 s, bloqueos de 10 min) y Recordatorio48HsScheduler (cada hora, ventana 48-49 h)
├── controller/      # REST Controllers (/api/v1/...)
└── exception/       # GlobalExceptionHandler (@RestControllerAdvice) y excepciones de dominio
```

---

## 3. Plan de Ejecución Paso a Paso (Con Gate de Testing)

### Paso 1: Infraestructura y Base de Datos
1. Configurar `docker-compose.yml` con **PostgreSQL 19.0** (`postgres:19-alpine`).
2. Inicializar proyecto Maven `3.10.3` con Spring Boot `4.2.0` y migraciones Flyway: esquema en `db/migration/` (`V1__init_schema.sql`, `V3__...`, `V4__...`) y seed de datos ficticios en `db/seed-dev/` (`V2__seed_datos_ficticios.sql`, `V3_1__seed_cbu_empleado_servicio.sql`), cargado **solo en los perfiles `dev` y `test`**. Producción corre con el perfil explícito `prod` (solo `db/migration`, sin datos demo); `MigracionesSinSeedIT` lo verifica.

### Paso 2: Implementación del Core Backend
1. Seguridad JWT y control de acceso por rol (`OWNER`, `ADMIN`, `EMPLEADO`, `CLIENTE`).
2. Gestión de Owner (métricas globales + habilitar/deshabilitar negocios).
3. Gestión de Negocio, Servicios (regla de duración dual) y Agendas de Empleados.
4. Motor de Turnos con bloqueo temporal de 10 minutos, simulación de pagos (Mercado Pago y Transferencia), política de 48 horas y bandeja de emails simulados.
5. Endpoints de Derechos ARCO (Ley 25.326).

### Paso 3: Suite de Testing Unitario con JUnit 5 y Mockito (GATE OBLIGATORIO)
Antes de tocar el frontend, escribir y ejecutar `mvn clean test` verificando todos estos escenarios con `@ExtendWith(MockitoExtension.class)`:
* `TurnoServiceTest`:
  * Creación exitosa de reserva con bloqueo temporal de 10 minutos.
  * Rechazo por superposición de horario (`SlotNoDisponibleException`).
  * Cálculo correcto de `horaFin` cuando `duracionDefinidaPorAdmin = true` vs. `false`.
  * Liberación automática de turnos vencidos (`bloqueoExpiraEn < now()`).
* `PagoSimuladoServiceTest`:
  * Aprobación vía Mercado Pago pasa turno directamente a `CONFIRMADO` y dispara email de confirmación.
  * Rechazo si el bloqueo de 10 minutos expiró.
  * Carga de comprobante de transferencia confirma el turno.
* `CancelacionServiceTest`:
  * Reprogramación por cliente con `≥ 48 hs` mantiene pago sin costo.
  * Reprogramación con `< 48 hs` lanza excepción de política.
  * Cancelación definitiva por cliente retiene el 100% (`reembolsado = false`).
  * Cancelación por emergencia de empleado exige motivo y permite reembolso del 100% (`reembolsado = true`).
* `OwnerServiceTest`:
  * Habilitar y deshabilitar negocio actualiza estado y bloquea nuevas reservas.
* `PrivacidadArcoServiceTest`:
  * Rechazo de registro sin aceptación de Ley 25.326.
  * Anonimización irreversible de datos personales al solicitar supresión.

### Paso 4: Frontend en React 19.3.0 (Último Paso)
Solo una vez que `mvn clean test` pase al 100%, construir la SPA en `frontend/` con:
1. Selector rápido de rol demo en pantalla de login (para probar Owner, Admin, Empleado y Cliente en un clic).
2. Portal público de reservas + checkout simulado con contador de 10:00 minutos.
3. Paneles diferenciados por rol (`OwnerDashboard`, `AdminDashboard`, `EmpleadoAgenda`, `ClienteMisTurnos`).
4. Visor interactivo de **Bandeja de Emails Simulados** (donde se pueden clicar los botones de *Reprogramar* y *Cancelar* del correo de 48 hs).
