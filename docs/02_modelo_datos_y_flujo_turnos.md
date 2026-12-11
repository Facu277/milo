# 02. Modelo de Datos (PostgreSQL 19.0) y Ciclo de Vida de Turnos

## 1. Esquema de Entidades Principales

| Entidad / Tabla | Columnas Clave | Restricciones y Reglas |
| :--- | :--- | :--- |
| **`owners`** | `id` (UUID PK), `nombre`, `email` (UNIQUE), `password_hash`, `rol` (`OWNER`) | Usuario único de nivel plataforma con acceso global. |
| **`negocios`** | `id` (UUID PK), `nombre`, `rubro`, `descripcion`, `direccion_local`, `telefono`, `email`, `cantidad_empleados`, `duracion_definida_por_admin` (BOOLEAN), `estado` (`HABILITADO` / `DESHABILITADO`), `motivo_suspension`, `cbu_alias`, `cbu` (VARCHAR 22, 22 dígitos), `mp_public_key`, `acepto_ley_25326` (BOOLEAN NOT NULL), `fecha_consentimiento` (TIMESTAMPTZ NOT NULL), `created_at` | Entidad raíz multi-tenant. El alta exige consentimiento expreso (Ley 25.326, art. 5). La `direccion_local` se copia como lugar de atención en cada turno. |
| **`servicios`** | `id` (UUID PK), `negocio_id` (FK), `nombre`, `descripcion`, `especializacion`, `monto_ars` (NUMERIC 12,2), `duracion_minutos` (INTEGER NULL), `activo` (BOOLEAN) | Pertenece a un Negocio. Si `duracion_definida_por_admin = true`, `duracion_minutos` es obligatorio. |
| **`usuarios_negocio`** | `id` (UUID PK), `negocio_id` (FK), `nombre_completo`, `email` (UNIQUE), `telefono`, `password_hash`, `rol` (`ADMIN` / `EMPLEADO`), `especializacion`, `activo` (BOOLEAN) | Pertenece a un Negocio. `especializacion` es una etiqueta descriptiva; los servicios que puede prestar se definen en `empleado_servicio`. |
| **`empleado_servicio`** | `empleado_id` (FK), `servicio_id` (FK), `negocio_id` (FK NOT NULL) | PK compuesta `(empleado_id, servicio_id)`. FKs compuestas con `negocio_id` impiden asignar servicios de otro negocio. Un turno solo puede reservarse con un par empleado/servicio habilitado aquí. |
| **`agendas_empleado`** | `id` (UUID PK), `negocio_id` (FK NOT NULL), `empleado_id` (FK), `servicio_id` (FK NULL), `dia_semana` (1-7), `hora_inicio` (TIME), `hora_fin` (TIME), `intervalo_minutos` (INTEGER), `duracion_personalizada_minutos` (INTEGER NULL) | Calcula slots libres sumando `duracion_servicio + intervalo_minutos`. El `negocio_id` debe coincidir con el del empleado (validado en `AgendaService`) y permite filtrar por tenant sin JOIN. |
| **`clientes`** | `id` (UUID PK), `nombre_completo`, `telefono`, `email` (UNIQUE), `dni`, `password_hash`, `acepto_ley_25326` (BOOLEAN NOT NULL), `fecha_consentimiento` (TIMESTAMP), `anonimizado` (BOOLEAN), `created_at` | Registro público con consentimiento expreso obligatorio (Ley 25.326). Entidad global: no lleva `negocio_id`; su visibilidad por negocio se resuelve en `cliente_negocio`. |
| **`cliente_negocio`** | `cliente_id` (FK), `negocio_id` (FK), `notas_internas` (TEXT NULL), `primer_turno_at` (TIMESTAMP) | PK compuesta `(cliente_id, negocio_id)`. Se crea al confirmarse el primer turno del cliente en ese negocio. Un `ADMIN` solo ve los clientes vinculados a su `negocio_id` (Ley 25.326, arts. 4 y 10). |
| **`turnos`** | `id` (UUID PK), `codigo_reserva` (VARCHAR UNIQUE), `negocio_id` (FK), `cliente_id` (FK), `empleado_id` (FK), `servicio_id` (FK), `fecha` (DATE), `hora_inicio` (TIME), `hora_fin` (TIME), `lugar`, `estado`, `monto_ars` (NUMERIC 12,2), `metodo_pago`, `comprobante_url`, `bloqueo_expira_en` (TIMESTAMP), `motivo_cancelacion`, `cancelado_por`, `reembolsado` (BOOLEAN), `created_at` | Índice único parcial en PostgreSQL sobre `(empleado_id, fecha, hora_inicio)` cuando `estado NOT IN ('CANCELADO', 'REPROGRAMADO')` para garantizar cero duplicación a nivel motor de BD. |
| **`notificaciones_simuladas`** | `id` (UUID PK), `negocio_id` (FK NOT NULL), `turno_id` (FK NULL), `destinatario_email`, `tipo_evento`, `asunto`, `cuerpo_html`, `acciones_json`, `enviado_at` | Persiste todos los emails simulados disparados por el sistema para visualización en el MVP. |

---

## 2. Resolución de Concurrencia: Bloqueo Temporal Anti-Duplicación

1. **Consulta de Disponibilidad Previa al Pago:** El cliente selecciona Servicio, Empleado y Día/Hora sobre los horarios realmente libres.
2. **Bloqueo Temporal (`Lock` de 10 minutos):** Al avanzar a la pantalla de pago, el turno se crea en estado **`PENDIENTE_PAGO`** con `bloqueo_expira_en = now() + 10 minutes`, bloqueando ese bloque horario en PostgreSQL para cualquier otro usuario.
3. **Confirmación Directa:** Al completarse el pago simulado en Mercado Pago o subirse el comprobante de transferencia dentro de esos 10 minutos, el turno pasa directamente a **`CONFIRMADO`** (sin estado intermedio de aprobación manual por el prestador).
4. **Cancelación por el Cliente antes de Pagar:** En la pantalla de pago el cliente tiene el botón **"Cancelar reserva"** (con confirmación). Llama a `POST /api/v1/clientes/me/turnos/{turnoId}/cancelar` sin cuerpo: el turno pasa a `CANCELADO` (`cancelado_por = 'CLIENTE'`, motivo "Checkout abandonado por el cliente antes de pagar.", sin emails) y el horario queda libre **al instante**, sin esperar el vencimiento. Si el cliente solo cierra o abandona la pantalla sin cancelar, el horario sigue reservado hasta que venzan los 10 minutos.
5. **Expiración Automática:** Una tarea programada en Spring Boot (`@Scheduled(fixedRate = 60000)`) detecta turnos en `PENDIENTE_PAGO` cuyo `bloqueo_expira_en < now()`, los pasa a `CANCELADO` (`cancelado_por = 'SISTEMA_EXPIRACION'`) y libera el horario instantáneamente.
   * **Liberación perezosa al ocupar un horario:** como la disponibilidad ya ignora los bloqueos vencidos, los caminos que ocupan un horario nuevo (reserva del cliente, alta manual del ADMIN, reasignación de prestador y reprogramación) no esperan al scheduler: en la misma transacción, con todas las validaciones superadas y antes de escribir, toman con `FOR UPDATE` los `PENDIENTE_PAGO` vencidos del mismo negocio, empleado, fecha y rango horario solapado y les aplican exactamente la misma expiración (`CANCELADO`, `SISTEMA_EXPIRACION`, sin emails). Así el índice único parcial y la exclusion constraint no devuelven un 409 espurio en el minuto posterior al vencimiento, y siguen siendo la garantía final ante operaciones concurrentes.

---

## 3. Máquina de Estados del Turno

* **`PENDIENTE_PAGO`**: Horario reservado temporalmente por 10 minutos mientras el cliente completa el checkout.
* **`CONFIRMADO`**: Pago acreditado o comprobante adjuntado. Turno firme visible para el Empleado, el Admin y el Cliente.
* **`EN_CURSO`**: El cliente asistió al local y el Empleado marcó el inicio de la prestación del servicio.
* **`FINALIZADO`**: El Empleado marcó la conclusión del servicio. Contabiliza en las métricas de turnos completados.
* **`REPROGRAMADO`**: El turno original fue movido a una nueva fecha/hora disponible conservando el pago; el horario anterior queda libre.
* **`CANCELADO`**: Turno dado de baja. Registra obligatoriamente quién canceló (`CLIENTE`, `EMPLEADO`, `ADMIN` o `SISTEMA_EXPIRACION`), el motivo y si corresponde reembolso.
