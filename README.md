# Milo — Gestión de Turnos y Servicios (SaaS multi-tenant)

MVP educativo para la gestión de servicios presenciales, reservas online con cobro anticipado (simulado), equipos y analítica de negocio. Moneda: ARS. Cumplimiento: Ley N.º 25.326.

## Estructura

```text
Milo/
├── CLAUDE.md        # Contexto maestro y reglas del proyecto
├── docs/            # Especificación funcional y técnica (01–06)
├── backend/         # Fase 1: Spring Boot 4.2 + Java 21 + PostgreSQL 19
└── frontend/        # Fase 2: React 19.3 + Vite + Tailwind (bloqueado hasta aprobar backend)
```

## Puesta en marcha

```bash
cp .env.example .env          # completar valores locales
cd backend && mvn clean test  # suite unitaria (JUnit 5 + Mockito)
cd backend && mvn spring-boot:run
```

### Perfiles y datos de demo

- `dev` (perfil por defecto) y `test`: Flyway aplica el esquema (`db/migration`) **y** el seed ficticio de `docs/05` (`db/seed-dev`), con las cuentas demo.
- `prod`: activar explícitamente (`SPRING_PROFILES_ACTIVE=prod`). Solo esquema, sin seed ni credenciales demo.

## Flujo Git

- `main`: solo versiones estables y etiquetadas (`vX.Y.Z`).
- `develop`: integración continua del trabajo.
- `feature/<modulo>`: una rama por módulo, se crea desde `develop` y se mergea a `develop`.
- `fix/<descripcion>`: correcciones.
- Commits con [Conventional Commits](https://www.conventionalcommits.org/es/): `feat`, `fix`, `test`, `docs`, `chore`, `refactor`.
- Prohibido mergear a `main` si `mvn clean test` falla.

Ver `CLAUDE.md` §8 para el detalle de versiones y tags.
