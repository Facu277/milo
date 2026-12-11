# 01. Especificación de Negocio, Roles y Métricas

## 1. Modelo SaaS Multi-Empresa (Multi-Tenant)

Milo permite que múltiples negocios independientes se registren dentro de la plataforma. Cada negocio opera bajo un esquema **multi-tenant aislado**, donde sus servicios, empleados, agendas, clientes y métricas están separados lógicamente del resto de las empresas.

* **Atención Exclusiva en Local:** Todos los servicios se realizan en la dirección física configurada al dar de alta el negocio. No existen visitas a domicilio.
* **Estado del Negocio:** Cada empresa puede encontrarse en estado `HABILITADO` (visible en el portal público y operativo) o `DESHABILITADO` (suspendido por el Owner; bloquea nuevas reservas y acceso operativo hasta su reactivación).

---

## 2. Matriz de Roles y Permisos

### 2.1. Owner (Dueño de la Plataforma Milo / Super Admin)
Es el propietario del ecosistema SaaS Milo. Supervisa la salud global de la plataforma y administra los negocios adheridos.
* **Gobernanza de Negocios:** Visualizar el listado completo de negocios registrados, inspeccionar sus empleados, servicios y volumen de actividad (turnos), y **Habilitar o Deshabilitar** cualquier negocio con registro de motivo.
* **Métricas Globales SaaS:**
  * Total de negocios activos vs. deshabilitados.
  * Volumen total de turnos procesados en toda la plataforma (`CONFIRMADO`, `EN_CURSO`, `FINALIZADO`, `CANCELADO`).
  * Facturación bruta acumulada (`ARS $`) movida a través de Milo y ranking de negocios con mayor actividad.
  * Total de empleados y clientes registrados en el ecosistema.
* **Auditoría de Actividad:** Registro de eventos críticos (altas de negocios, suspensiones, volumen de notificaciones simuladas enviadas).

### 2.2. Admin (Dueño o Encargado de un Negocio)
Administra de forma integral su propio negocio dentro de Milo.
* **CRUD de Servicios:** Alta, edición, activación/desactivación y baja lógica de servicios (nombre, descripción, especialización, monto en `ARS $` y duración opcional).
* **CRUD de Empleados:** Alta de prestadores, asignación de roles y especializaciones.
* **CRUD de Turnos:** Visualización global de la agenda del negocio, creación manual, reasignación y cancelación.
* **CRUD de Cartera de Clientes:** Consulta de historial de reservas, datos de contacto y notas internas.
* **Configuración del Negocio:** Edición de descripción, dirección del local, cantidad de empleados, datos de cobro (Mercado Pago / CBU-Alias) y **switch de regla de duración** (fija por Admin o flexible por Empleado).
* **También puede actuar como Prestador:** Un Admin puede tener agenda propia y atender turnos si presta servicios directamente.

### 2.3. Empleado (Prestador de Servicios)
Opera con una **vista aislada** enfocada exclusivamente en su propia agenda y servicios asignados.
* **Gestión de Disponibilidad:** Configura sus días laborales, franjas horarias y su **tiempo de intervalo (buffer)** entre turno y turno.
* **Duración de Servicio (Modo Flexible):** Si el Admin desactiva la duración fija a nivel servicio, el Empleado define cuántos minutos le toma cada servicio según su ritmo de trabajo.
* **Ejecución de Turnos:** Visualiza únicamente los turnos asignados a su usuario. Cambia el estado del turno a `EN_CURSO` cuando llega el cliente al local y a `FINALIZADO` al concluir.
* **Cancelación por Emergencia / Imprevisto:** Puede cancelar un turno confirmado ingresando un motivo obligatorio. Esto dispara un correo automático al cliente ofreciéndole reprogramar sin cargo o cancelar con reembolso del 100%.

### 2.4. Cliente (Usuario Final)
Autogestiona sus turnos desde la web pública de reservas mediante registro e inicio de sesión.
* **Exploración y Reserva:** Selecciona negocio, servicio, empleado (o cualquiera disponible), día y horario actualizado en tiempo real.
* **Pago Anticipado:** Abona el servicio mediante Mercado Pago (simulado) o transferencia bancaria adjuntando comprobante dentro de la ventana de 15 minutos.
* **Autogestión (`Mis Turnos`):** Puede reprogramar su turno (si faltan ≥ 48 hs) o cancelarlo definitivamente aceptando la política de no devolución.

---

## 3. Tablero de Métricas Accionables para el Admin del Negocio

1. **Dimensión Económica (`ARS $`):**
   * Facturación total por período (diaria, semanal, mensual) y variación porcentual.
   * Ingresos desglosados por **Servicio** y por **Empleado**.
   * Distribución por medio de pago (**Mercado Pago** vs. **Transferencia Bancaria**).
   * Balance de cancelaciones: dinero retenido por cancelaciones de clientes vs. dinero reembolsado por emergencias de empleados.
   * Ticket promedio por reserva confirmada.
2. **Dimensión Operativa:**
   * Conteo y porcentaje de turnos por estado (`CONFIRMADO`, `EN_CURSO`, `FINALIZADO`, `REPROGRAMADO`, `CANCELADO`).
   * **Tasa de ocupación por empleado:** horas reservadas / horas totales disponibles configuradas.
   * Tasa de cancelación y reprogramación con ranking de motivos.
   * Franjas horarias y días de la semana con mayor demanda.
3. **Dimensión de Crecimiento de Clientes:**
   * Clientes nuevos vs. clientes recurrentes.
   * Tasa de retención (clientes con 2 o más turnos finalizados).
   * Top clientes por frecuencia y gasto acumulado.
