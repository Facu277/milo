# Milo — Gestión de Turnos y Servicios (SaaS multi-tenant)

MVP educativo para la gestión de servicios presenciales, reservas online con cobro anticipado (simulado), equipos y analítica de negocio. Moneda: ARS. Cumplimiento: Ley N.º 25.326.

## Estructura

```text
Milo/
├── CLAUDE.md        # Contexto maestro y reglas del proyecto
├── docs/            # Especificación funcional y técnica (01–06)
├── backend/         # Fase 1: Spring Boot 4.2 + Java 21 + PostgreSQL 19
└── frontend/        # Fase 2: React 19.3 + Vite + Tailwind + TanStack Query
```

## Puesta en marcha

```bash
cp .env.example .env          # completar valores locales (ver "Secretos")
docker compose up -d          # PostgreSQL 19 en 127.0.0.1:5434
cd backend && mvn clean test  # suite unitaria (JUnit 5 + Mockito)
cd backend && mvn clean verify  # + tests de integración (Testcontainers, requiere Docker) y cobertura
cd backend && mvn spring-boot:run  # perfil dev (lo activa el pom)
```

Frontend (SPA en http://localhost:5173):

```bash
cd backend && SERVER_PORT=8081 mvn spring-boot:run   # API en el puerto que espera el frontend
cd frontend && cp .env.example .env.local            # VITE_API_URL=http://localhost:8081
cd frontend && npm install && npm run dev
cd frontend && npm run build    # tsc + vite build
cd frontend && npm run lint
cd frontend && npm test         # Vitest + Testing Library
```

El JWT vive solo en memoria: recargar la página pide volver a ingresar (decisión de seguridad).

### Secretos

- `JWT_SECRET`: generá uno propio de al menos 32 bytes aleatorios, p. ej. `openssl rand -base64 48`. La aplicación **no arranca** (salvo en el perfil `test`) si queda el valor de ejemplo de `.env.example` o uno trivial.
- `DB_PASSWORD` / `POSTGRES_PASSWORD`: el valor de ejemplo `cambiar_esto` solo se tolera en `dev` (la base de docker-compose escucha únicamente en `127.0.0.1`); con cualquier otro perfil la aplicación no arranca.

### Perfiles y datos de demo

No hay perfil por defecto (fail-closed): sin perfil explícito la aplicación aplica solo el esquema, sin datos demo.

- `dev`: Flyway aplica el esquema (`db/migration`) **y** el seed ficticio de `docs/05` (`db/seed-dev`), con las cuentas demo. `mvn spring-boot:run` lo activa desde el `pom.xml` (propiedad `milo.run.profile`); con el jar, `SPRING_PROFILES_ACTIVE=dev`.
- `test`: igual que `dev`, solo para los tests de integración (`@ActiveProfiles("test")`, PostgreSQL efímero de Testcontainers).
- `prod`: `SPRING_PROFILES_ACTIVE=prod` (o `mvn spring-boot:run -Dmilo.run.profile=prod`). Solo esquema, sin seed ni credenciales demo.
- Guarda de arranque (`GuardiaArranque`): si `spring.flyway.locations` incluye `db/seed-dev` sin el perfil `dev` o `test` activo, la aplicación aborta con un mensaje que explica cómo corregirlo.

### Límites de intentos y proxy inverso

Login y registros públicos se limitan por IP (IPv6 agrupada por /64) y endpoint, el login además por email (logins fallidos), y la rectificación/supresión ARCO y el alta de empleados por usuario autenticado (`milo.seguridad.limite-intentos.*`, respuesta `429` con `Retry-After`). El estado vive en memoria (una sola instancia).

La IP se toma de la conexión (`getRemoteAddr()`). **Sin proxy** no configurar nada: si se aceptara `X-Forwarded-For`, cualquiera podría falsificar su IP. **Detrás de un proxy inverso / load balancer** que sobrescriba `X-Forwarded-For`, definir `SERVER_FORWARD_HEADERS_STRATEGY=native` (o `framework`), para que el límite se aplique a la IP real del cliente y no a la del proxy.

## Flujo Git

- `main`: solo versiones estables y etiquetadas (`vX.Y.Z`).
- `develop`: integración continua del trabajo.
- `feature/<modulo>`: una rama por módulo, se crea desde `develop` y se mergea a `develop`.
- `fix/<descripcion>`: correcciones.
- Commits con [Conventional Commits](https://www.conventionalcommits.org/es/): `feat`, `fix`, `test`, `docs`, `chore`, `refactor`.
- Prohibido mergear a `main` si `mvn clean test` falla.

Ver `CLAUDE.md` §8 para el detalle de versiones y tags.
