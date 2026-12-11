# 03. Pagos, Política de Cancelación y Notificaciones

## 1. Esquema de Pagos (Simulación MVP)

Todos los montos se expresan y procesan en **Pesos Argentinos (`ARS $`)**. El backend expone endpoints dedicados para simular ambos medios de pago:

1. **Pasarela Online — Mercado Pago (Simulado):**
   * `POST /api/v1/pagos/mercadopago/simular`
   * Recibe `turnoId` y `resultado` (`APROBADO` / `RECHAZADO`).
   * Si es `APROBADO` y el bloqueo de 10 minutos sigue vigente, actualiza el turno a `CONFIRMADO` y dispara el email de confirmación.
2. **Transferencia Bancaria con Comprobante:**
   * **Datos para transferir:** `GET /api/v1/pagos/transferencia/datos/{turnoId}` (rol `CLIENTE`, titular del turno). Solo lectura: no cambia el turno ni extiende el bloqueo.
     * El portal público (`NegocioPublicoResponse`) **no** expone CBU ni alias, porque el CBU de un titular persona física puede ser un dato personal (Ley 25.326). Estos datos se entregan solo al cliente que tiene un checkout abierto en ese negocio.
     * Respuesta `200`:
       ```json
       {
         "turnoId": "uuid",
         "codigoReserva": "TRN-ABC234",
         "negocioNombre": "Estudio Estético Belgrano",
         "cbu": "0000003100045892104412",
         "cbuAlias": "ESTETICA.BELGRANO.MP",
         "montoArs": 28500.00,
         "bloqueoExpiraEn": "2026-12-11T10:10:00-03:00"
       }
       ```
       `cbu` o `cbuAlias` pueden venir en `null` si el negocio informó solo uno de los dos. `codigoReserva` sirve como referencia para el concepto de la transferencia y `bloqueoExpiraEn` marca el límite para subir el comprobante.
     * Errores (`ProblemDetail` con `codigo`), los mismos que el pago para el estado del turno:

       | Status | `codigo` | Caso |
       | :--- | :--- | :--- |
       | `401` | `NO_AUTENTICADO` | Sin token. |
       | `403` | `ACCESO_DENEGADO` | Rol distinto de `CLIENTE`. |
       | `404` | `RECURSO_NO_ENCONTRADO` | El turno no existe o es de otro cliente. |
       | `422` | `TURNO_NO_PENDIENTE_PAGO` | El turno no está en `PENDIENTE_PAGO`. |
       | `422` | `BLOQUEO_EXPIRADO` | Venció el bloqueo de 10 minutos. |
       | `422` | `NEGOCIO_NO_DISPONIBLE` | El negocio está `DESHABILITADO`. |
       | `409` | `TRANSFERENCIA_NO_DISPONIBLE` | El negocio no tiene CBU ni alias. La UI ofrece solo Mercado Pago. |

       En el seed, el Centro Kinésico Integral no tiene CBU ni alias (además está `DESHABILITADO`).
   * **Comprobante:** `POST /api/v1/pagos/transferencia/comprobante`
   * Recibe `turnoId` y metadatos/archivo simulado del comprobante (`comprobante.pdf` / `.jpg`) antes de vencer los 10 minutos.
   * Si el negocio no tiene CBU ni alias responde `409 TRANSFERENCIA_NO_DISPONIBLE` y el turno sigue `PENDIENTE_PAGO`.
   * Actualiza el turno a `CONFIRMADO` y lo deja disponible para auditoría contable del Admin.

---

## 2. Política Asimétrica de Cancelación y Reprogramación (Regla de 48 Horas)

| Escenario | Regla Operativa | Impacto Económico (`ARS $`) |
| :--- | :--- | :--- |
| **Reprogramación por el Cliente (`≥ 48 hs` antes)** | Permitida desde su panel o desde el botón del email recordatorio de 48 hs. Puede elegir cualquier otro slot libre del mismo servicio. | **Sin costo adicional.** Se traslada el 100% del pago al nuevo turno. |
| **Cancelación del Checkout antes de Pagar (`PENDIENTE_PAGO`)** | En la pantalla de pago, botón **"Cancelar reserva"** con un diálogo de confirmación. `POST /api/v1/clientes/me/turnos/{turnoId}/cancelar` sin cuerpo (no exige `aceptoNoReembolso`). | **No hubo pago, no hay nada que devolver.** El turno pasa a `CANCELADO` (`canceladoPor = CLIENTE`) y el horario se libera al instante. Si el cliente solo abandona la pantalla, el horario sigue reservado hasta que venzan los 10 minutos. |
| **Cancelación Definitiva por el Cliente (cualquier momento)** | El cliente elige cancelar sin reprogramar. Se despliega un modal con **advertencia explícita de no devolución** antes de confirmar. | **Sin devolución de dinero.** El negocio retiene el 100% abonado en concepto de reserva de agenda. |
| **Cancelación Tardía (`< 48 hs`) o Ausencia (`No-Show`)** | A menos de 48 horas del inicio del turno se bloquea la opción de reprogramación gratuita. | **Sin devolución de dinero.** El negocio conserva el 100% del importe. |
| **Cancelación por Emergencia / Imprevisto del Empleado** | El empleado cancela indicando motivo obligatorio. Se envía email inmediato al cliente con botones para **Reprogramar** o **Cancelar con Reembolso**. | Si reprograma: **sin costo**. Si elige cancelar: **Reembolso del 100%** del dinero al cliente (`reembolsado = true`). |

### 2.1. Estado del turno tras una cancelación por emergencia del prestador

No existe un estado propio para "cancelado por el negocio" (los estados de docs/02 §3 son fijos). La emergencia **no** pasa el turno a `CANCELADO`:

1. **Quién la dispara:**
   * El `EMPLEADO`, o el `ADMIN` que presta el servicio, sobre un turno propio: `POST /api/v1/empleado/turnos/{turnoId}/cancelar-emergencia`, con `canceladoPor = EMPLEADO` o `ADMIN` según el rol.
   * El `ADMIN` sobre cualquier turno `CONFIRMADO` de su negocio: `POST /api/v1/admin/turnos/{turnoId}/cancelar`, con `canceladoPor = ADMIN`.
   * En ambos casos el motivo es obligatorio (`400 MOTIVO_CANCELACION_REQUERIDO`) y solo aplica a turnos `CONFIRMADO`.
2. **Estado resultante:** el turno **sigue `CONFIRMADO`**, con `canceladoPor` y `motivoCancelacion` informados y `reembolsado = false`. Se genera el Email 3. En `TurnoResponse` aparece como `esperandoDecisionCliente = true`, `reprogramable = true` y `cancelable = true`.
3. **Mientras espera la decisión del cliente:**
   * El horario sigue ocupado.
   * El importe sigue retenido y cuenta en la facturación bruta.
   * No se envía el recordatorio de 48 hs.
   * No se puede pasar a `EN_CURSO` ni reasignar el empleado (`422 TURNO_CANCELADO_POR_IMPREVISTO`).
   * Una segunda emergencia sobre el mismo turno responde `409 CANCELACION_EMERGENCIA_YA_NOTIFICADA`.
4. **Decisión del cliente:**
   * **Reprogramar sin cargo:** `POST /api/v1/clientes/me/turnos/{turnoId}/reprogramar`. **No** aplica la regla de 48 hs. El turno original pasa a `REPROGRAMADO` y conserva `canceladoPor`/`motivo`. Se crea un turno nuevo `CONFIRMADO` con el mismo monto, medio de pago y comprobante, y se envía el Email 1.
   * **Cancelar con reembolso:** `POST /api/v1/clientes/me/turnos/{turnoId}/cancelar-con-reembolso`, o también `.../cancelar`, que en este caso no exige `aceptoNoReembolso`. El turno pasa a `CANCELADO` con `reembolsado = true` y conserva `canceladoPor` (`EMPLEADO`/`ADMIN`), porque el origen fue el negocio. Sobre un turno que no espera decisión, `cancelar-con-reembolso` responde `422 REEMBOLSO_NO_CORRESPONDE`.
5. **Cierre forzado:** si el cliente nunca responde, el `ADMIN` puede volver a usar `POST /api/v1/admin/turnos/{turnoId}/cancelar` sobre ese turno. Lo cierra como `CANCELADO` con `reembolsado = true`.

---

## 3. Automatizaciones de Comunicación (Bandeja de Emails Simulados)

Cada evento guarda un registro en la tabla `notificaciones_simuladas` consultable vía `GET /api/v1/notificaciones-simuladas`:

1. **Email 1 — Confirmación de Compra y Turno (Inmediato tras el pago):**
   * **Asunto:** `Confirmación de tu turno en [Nombre Negocio] — [Servicio]`
   * **Contenido:** Resumen del servicio comprado, monto abonado (`ARS $`), medio de pago, fecha, hora exacta, empleado asignado, dirección del local y cláusula resumida de política de 48 hs / no reembolso.
2. **Email 2 — Recordatorio Unificado de Asistencia (48 horas antes del turno):**
   * **Disparador:** Scheduler automático cada hora (`@Scheduled(cron = "0 0 * * * *")`) que toma los turnos `CONFIRMADO` cuyo inicio cae en la ventana `(now + 48 h, now + 49 h]`, o botón manual en el MVP *"Simular disparo recordatorio 48 hs"*.
   * **Por qué esa ventana:** el email siempre sale con al menos 48 hs de anticipación, así el botón `[Reprogramar Turno]` sigue cumpliendo la regla de `≥ 48 hs` al momento de recibirlo.
   * **Sin duplicados:** se envía como máximo un `RECORDATORIO_48HS` por `turno_id` (verificado en el servicio y respaldado por la base).
   * **Asunto:** `Recordatorio: Tu turno en [Nombre Negocio] es en 48 horas`
   * **Contenido:** Detalle completo de fecha, hora, profesional y dirección del local + botones de acción:
     * `[Reprogramar Turno]`: Redirige al selector de fechas/horarios disponibles del negocio.
     * `[Cancelar Turno]`: Redirige a la pantalla de cancelación con advertencia destacada: *"Si cancelás este turno sin reprogramar, no se te devolverá el dinero abonado."*
3. **Email 3 — Notificación de Cancelación por Imprevisto del Prestador (Inmediato):**
   * **Asunto:** `Aviso importante sobre tu turno en [Nombre Negocio]`
   * **Contenido:** Informa el motivo ingresado por el empleado y ofrece dos botones directos: `[Reprogramar sin cargo]` o `[Cancelar y recibir reembolso del 100%]`.
4. **Roadmap Fase 2 — WhatsApp Business API:**
   * Arquitectura preparada con interfaz `NotificacionProvider` para incorporar WhatsApp en futuras iteraciones.
