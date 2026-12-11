# 03. Pagos, Política de Cancelación y Notificaciones

## 1. Esquema de Pagos (Simulación MVP)

Todos los montos se expresan y procesan en **Pesos Argentinos (`ARS $`)**. El backend expone endpoints dedicados para simular ambos medios de pago:

1. **Pasarela Online — Mercado Pago (Simulado):**
   * `POST /api/v1/pagos/mercadopago/simular`
   * Recibe `turnoId` y `resultado` (`APROBADO` / `RECHAZADO`).
   * Si es `APROBADO` y el bloqueo de 15 minutos sigue vigente, actualiza el turno a `CONFIRMADO` y dispara el email de confirmación.
2. **Transferencia Bancaria con Comprobante:**
   * `POST /api/v1/pagos/transferencia/comprobante`
   * Recibe `turnoId` y metadatos/archivo simulado del comprobante (`comprobante.pdf` / `.jpg`) antes de vencer los 15 minutos.
   * Actualiza el turno a `CONFIRMADO` y lo deja disponible para auditoría contable del Admin.

---

## 2. Política Asimétrica de Cancelación y Reprogramación (Regla de 48 Horas)

| Escenario | Regla Operativa | Impacto Económico (`ARS $`) |
| :--- | :--- | :--- |
| **Reprogramación por el Cliente (`≥ 48 hs` antes)** | Permitida desde su panel o desde el botón del email recordatorio de 48 hs. Puede elegir cualquier otro slot libre del mismo servicio. | **Sin costo adicional.** Se traslada el 100% del pago al nuevo turno. |
| **Cancelación Definitiva por el Cliente (cualquier momento)** | El cliente elige cancelar sin reprogramar. Se despliega un modal con **advertencia explícita de no devolución** antes de confirmar. | **Sin devolución de dinero.** El negocio retiene el 100% abonado en concepto de reserva de agenda. |
| **Cancelación Tardía (`< 48 hs`) o Ausencia (`No-Show`)** | A menos de 48 horas del inicio del turno se bloquea la opción de reprogramación gratuita. | **Sin devolución de dinero.** El negocio conserva el 100% del importe. |
| **Cancelación por Emergencia / Imprevisto del Empleado** | El empleado cancela indicando motivo obligatorio. Se envía email inmediato al cliente con botones para **Reprogramar** o **Cancelar con Reembolso**. | Si reprograma: **sin costo**. Si elige cancelar: **Reembolso del 100%** del dinero al cliente (`reembolsado = true`). |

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
