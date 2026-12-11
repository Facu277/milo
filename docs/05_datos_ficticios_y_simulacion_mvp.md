# 05. Dataset Ficticio y Guía de Simulación para el MVP Educativo

Este dataset se carga automáticamente **solo en los perfiles `dev` y `test`**, mediante migraciones Flyway ubicadas en `backend/src/main/resources/db/seed-dev/` (separadas del esquema en `db/migration/`):

* `V2__seed_datos_ficticios.sql`: owner, negocios, usuarios de negocio, clientes, servicios, agendas, turnos `TRN-101`…`TRN-105` y cartera `cliente_negocio`.
* `V3_1__seed_cbu_empleado_servicio.sql`: CBU de los negocios, habilitaciones `empleado_servicio` y agendas extra de la Barbería (depende del esquema de `V3`).

`db/seed-dev` solo figura en `spring.flyway.locations` de `application-dev.yml` y `application-test.yml`. En **producción** (perfil explícito `prod`, ver `application-prod.yml`) Flyway aplica únicamente `db/migration` (`V1 → V3 → V4`): no se crean estas cuentas ni sus credenciales demo. Las contraseñas de abajo se documentan solo aquí; en el SQL viven únicamente como hashes BCrypt.

---

## 1. Usuarios Ficticios Precargados

| Rol | Nombre Completo | Email | Contraseña Demo | Negocio Asociado |
| :--- | :--- | :--- | :--- | :--- |
| **Owner (SaaS)** | Martín Valenzuela | `owner@milo.app` | `MiloOwner2026!` | Plataforma Global Milo |
| **Admin (Negocio 1)** | Lucía Fernández | `lucia@esteticabelgrano.com.ar` | `Admin123!` | Estudio Estético Belgrano |
| **Empleado (Negocio 1)** | Sofía Méndez | `sofia@esteticabelgrano.com.ar` | `Empleado123!` | Estudio Estético Belgrano |
| **Empleado (Negocio 1)** | Camila Rojas | `camila@esteticabelgrano.com.ar` | `Empleado123!` | Estudio Estético Belgrano |
| **Admin (Negocio 2)** | Diego Pereyra | `diego@barberianorte.com.ar` | `Admin123!` | Barbería & Club Norte |
| **Empleado (Negocio 2)** | Lucas Sosa | `lucas@barberianorte.com.ar` | `Empleado123!` | Barbería & Club Norte |
| **Admin (Negocio 3)** | Valeria Gómez | `valeria@kinesiocentro.com.ar` | `Admin123!` | Centro Kinésico Integral *(Deshabilitado)* |
| **Cliente 1** | Juan Ignacio Pérez | `juan.perez@gmail.com` | `Cliente123!` | Multi-negocio |
| **Cliente 2** | María Florencia Díaz | `flor.diaz@hotmail.com` | `Cliente123!` | Multi-negocio |
| **Cliente 3** | Tomás Gutiérrez | `tomas.g@yahoo.com.ar` | `Cliente123!` | Multi-negocio |

---

## 2. Negocios Ficticios Precargados

1. **`Estudio Estético Belgrano`** (`HABILITADO`):
   * **Rubro:** Estética y Cuidado Personal | **Dirección:** Av. Cabildo 2140, Piso 2, CABA, Argentina
   * **Cantidad Empleados:** 3 | **Regla Duración:** Definida por Admin (`true`)
   * **Cobro:** Alias `ESTETICA.BELGRANO.MP` | CBU `0000003100045892104412`
2. **`Barbería & Club Norte`** (`HABILITADO`):
   * **Rubro:** Barbería y Peluquería Masculina | **Dirección:** Calle Gorriti 4520, Palermo, CABA, Argentina
   * **Cantidad Empleados:** 2 | **Regla Duración:** Flexible por Empleado (`false`)
   * **Cobro:** Alias `BARBERIA.NORTE.ARS` | CBU `0000003100099123450088`
3. **`Centro Kinésico Integral`** (`DESHABILITADO` por el Owner):
   * **Rubro:** Kinesiología y Rehabilitación Física | **Dirección:** Av. Santa Fe 3310, PB, CABA, Argentina
   * **Motivo Suspensión:** *Documentación comercial pendiente de verificación.*

---

## 3. Servicios Ficticios (`ARS $`)

* `SRV-01` (**Estudio Estético Belgrano**): *Limpieza Facial Profunda* — Especialización: Cosmiatría — `$ 28.500` — `60 min` (Fija Admin)
* `SRV-02` (**Estudio Estético Belgrano**): *Manicuría Semipermanente* — Especialización: Manicuría — `$ 18.000` — `45 min` (Fija Admin)
* `SRV-03` (**Estudio Estético Belgrano**): *Lifting de Pestañas* — Especialización: Mirada y Cejas — `$ 22.000` — `50 min` (Fija Admin)
* `SRV-04` (**Barbería & Club Norte**): *Corte Clásico + Barba* — Especialización: Barbería Integral — `$ 16.500` — Flexible Empleado (`45-60 min`)
* `SRV-05` (**Barbería & Club Norte**): *Corte Degradé (Fade)* — Especialización: Estilismo Urbano — `$ 12.000` — Flexible Empleado (`30-45 min`)

---

### 3.1. Asignación Empleado ↔ Servicio (`empleado_servicio`, V3)

* **Sofía Méndez:** SRV-01 Limpieza Facial Profunda, SRV-03 Lifting de Pestañas
* **Camila Rojas:** SRV-02 Manicuría Semipermanente
* **Lucas Sosa:** SRV-04 Corte Clásico + Barba, SRV-05 Corte Degradé (Fade, 40 min)
* **Diego Pereyra (Admin que presta):** SRV-05 Corte Degradé (Fade), SRV-04 Corte Clásico + Barba (55 min)

Cada par tiene al menos una agenda (mar-sáb en la barbería) con su duración personalizada.

---

## 4. Turnos Precargados

* `TRN-101`: Juan Ignacio Pérez con Sofía Méndez — Limpieza Facial Profunda — Mañana 10:00 hs — `CONFIRMADO` — `$ 28.500` (Mercado Pago)
* `TRN-102`: María Florencia Díaz con Camila Rojas — Manicuría Semipermanente — Hoy hora actual — `EN_CURSO` — `$ 18.000` (Transferencia)
* `TRN-103`: Tomás Gutiérrez con Sofía Méndez — Lifting de Pestañas — Ayer 16:00 hs — `FINALIZADO` — `$ 22.000` (Mercado Pago)
* `TRN-104`: Juan Ignacio Pérez con Lucas Sosa — Corte Clásico + Barba — En 48 hs, 11:00 hs — `CONFIRMADO` — `$ 16.500` (Mercado Pago)
* `TRN-105`: Tomás Gutiérrez con Diego Pereyra — Corte Degradé (Fade) — Hace 3 días — `CANCELADO` — `$ 12.000` (Retenido - Canceló cliente)
