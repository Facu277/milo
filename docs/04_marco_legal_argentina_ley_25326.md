# 04. Cumplimiento Normativo: Ley N.º 25.326 de Protección de Datos Personales (Argentina)

Dado que **Milo** opera en la República Argentina y recolecta datos personales identificatorios y transaccionales de clientes, empleados y dueños de negocios, el diseño del sistema implementa los principios de la **Ley Nacional N.º 25.326** y su Decreto Reglamentario N.º 1558/2001.

---

## 1. Principios Aplicados en la Arquitectura

1. **Consentimiento Libre, Expreso e Informado (Art. 5):**
   * Todo formulario de alta (registro de Negocio y registro de Cliente) exige marcar un checkbox obligatorio no pre-marcado (`aceptoLey25326 = true`) aceptando la Política de Privacidad.
   * El backend rechaza con `400 Bad Request` cualquier intento de registro sin consentimiento expreso y guarda `fecha_consentimiento` (en `clientes` para clientes y en `negocios` para el alta de negocio).
   * **Riesgo asumido del MVP — consentimiento sin verificar el email:** el alta no envía un email de verificación (doble opt-in), así que `fecha_consentimiento` prueba que *alguien* aceptó la política con ese email, no que lo hizo el titular de la casilla. Un tercero podría registrar una cuenta con un email ajeno (el titular real no recibió nada ni puede probar que no consintió). Se acepta para el MVP educativo porque los emails son simulados (bandeja `notificaciones_simuladas`, sin envío real); antes de operar con datos reales se debe agregar la verificación del email antes de considerar válido el consentimiento y de enviar comunicaciones.
2. **Calidad y Minimización de Datos (Art. 4):**
   * Solo se solicitan datos estrictamente necesarios (`nombre_completo`, `email`, `telefono`, `dni` opcional). No se almacenan datos sensibles.
3. **Finalidad y Confidencialidad Multi-Tenant (Arts. 4 y 10):**
   * Los datos de clientes que reservan en un negocio solo son accesibles para ese comercio. Queda prohibido cruzar carteras entre distintos negocios del SaaS.
   * Implementación: la tabla `cliente_negocio` vincula cada cliente solo con los negocios donde confirmó turnos; las consultas de cartera del `ADMIN` se filtran siempre por ese vínculo y su `negocio_id`.
   * Checkouts sin pago: en un turno `PENDIENTE_PAGO` (o `CANCELADO` sin pago acreditado) el personal del negocio (`ADMIN` / `EMPLEADO`) ve al cliente enmascarado (inicial + `***`, sin `clienteId`); la identidad se revela al confirmarse el pago, que es cuando nace el vínculo. El cliente titular siempre ve sus propios datos completos.
4. **Seguridad de la Información (Art. 9):**
   * Contraseñas hasheadas con `BCryptPasswordEncoder`, tokens JWT firmados, aislamiento por `negocio_id` en repositorios JPA y control de acceso por rol (`@PreAuthorize`).
   * Las operaciones irreversibles o que cambian la credencial de acceso exigen reautenticación con la contraseña actual (ver §1.5), y los endpoints que permiten adivinar contraseñas o enumerar cuentas tienen límite de intentos (`429 DEMASIADOS_INTENTOS` con `Retry-After`): login y registros por IP (IPv6 agrupada por /64) y por email en el login; rectificación/supresión ARCO y alta de empleado por usuario autenticado.
   * Los `toString()` de los requests con credenciales o datos personales enmascaran email, teléfono, DNI, CBU y contraseñas (`***`), y los logs solo registran ids.
5. **Ejercicio de Derechos ARCO (Arts. 14 y 16 — Acceso, Rectificación, Actualización y Supresión):**
   * Endpoints dedicados para el Cliente (`/api/v1/clientes/me/privacidad`):
     * `GET /exportar`: Devuelve un JSON estructurado con todos sus datos personales y reservas: datos de la cuenta (sin hash de contraseña) y fecha de consentimiento, turnos de todos los negocios, emails simulados recibidos y, por cada negocio vinculado (`cliente_negocio`), el nombre del negocio, `primer_turno_at` y las **notas internas** que ese negocio registró sobre el titular (`notasInternas`, `null` si no hay). El art. 14 da acceso a todos los datos que se tienen del titular, incluidas las anotaciones de cada responsable; solo se exportan los vínculos del propio titular, nunca notas sobre otros clientes.
     * `PATCH /rectificar`: Actualiza nombre, teléfono, email y/o **DNI** (todos opcionales, al menos uno). El DNI sigue la misma regla que el registro (7 u 8 dígitos, sin puntos); enviar `"dni": ""` lo quita, por ser un dato opcional. No existe restricción de unicidad sobre el DNI en la base. Si cambia el email se emite un token nuevo y el anterior deja de ser válido. Enviar valores idénticos a los actuales responde `200` sin cambios.
       * **Cambio de email = reautenticación:** el email es la credencial de login, así que si cambia se exige `"passwordActual"` (verificada con BCrypt contra el hash de la cuenta). Sin ella responde `400 PASSWORD_ACTUAL_REQUERIDA`; incorrecta, `403 PASSWORD_ACTUAL_INCORRECTA` (403 y no 401: la sesión sigue vigente y el frontend no debe cerrarla). La contraseña se verifica **antes** de comprobar si el email nuevo está ocupado, así el `409 EMAIL_YA_REGISTRADO` solo lo obtiene quien conoce la contraseña de la cuenta. Nombre, teléfono y DNI no la piden.
       * Límite por usuario (`milo.seguridad.limite-intentos.maximo-por-usuario`, por defecto 10 por minuto): frena la enumeración de cuentas vía el `409` y la adivinación de la contraseña con un token robado.
     * `DELETE /suprimir`: Requiere `{"confirmo": true, "passwordActual": "..."}`. Sin `passwordActual` → `400` de validación; incorrecta → `403 PASSWORD_ACTUAL_INCORRECTA` (se verifica antes de evaluar los turnos). Mismo límite por usuario que la rectificación. Ejecuta **anonimización irreversible** de datos personales (`nombre_completo = "Usuario Anonimizado"`, `email = "anon_<uuid>@milo.local"`, `telefono = "0000000000"`, `dni = null`, `anonimizado = true`) preservando únicamente los registros contables disociados de turnos abonados. Además disocia los datos derivados:
       * **Notas internas:** se borran (`notas_internas = null`) en todos los vínculos `cliente_negocio` del titular; los vínculos se conservan.
       * **Notificaciones simuladas:** destinatario = email anonimizado y cuerpo neutro (se conserva el registro de envío).
       * **Comprobantes de transferencia:** el nombre de archivo elegido por el cliente se reemplaza por uno neutro.
       * **Motivo de cancelación (`turnos.motivo_cancelacion`)**, según quién lo redactó (`cancelado_por`):
         * `CLIENTE`: si es texto libre del titular, se reemplaza completo por `"[suprimido por solicitud ARCO]"`. Los textos fijos generados por el sistema (p. ej. "Cancelación definitiva del cliente sin reprogramar…") se conservan porque no contienen datos personales.
         * `EMPLEADO` / `ADMIN`: lo redactó el negocio y justifica el reembolso del 100 %, por lo que no se borra; se reemplazan por `"[dato suprimido]"` los identificadores literales del titular (nombre completo y sus partes de 3+ letras, email, teléfono y DNI, sin distinguir mayúsculas). Es un esfuerzo razonable: variantes no literales (sin tildes, apodos) no se detectan.
         * `SISTEMA_EXPIRACION`: texto fijo del sistema, se conserva.
       * Los checkouts `PENDIENTE_PAGO` se cancelan; si hay turnos en curso o confirmados que aún no terminaron, la supresión se rechaza con `409` hasta que el titular los cancele, reprograme o finalicen.

---

## 2. Cláusula Legal Obligatoria (Disposición AAIP N.º 14/2018)

Visible en el pie de los formularios de registro y en la vista de Privacidad:

> *"El titular de los datos personales tiene la facultad de ejercer el derecho de acceso a los mismos en forma gratuita a intervalos no inferiores a seis meses, salvo que se acredite un interés legítimo al efecto conforme lo establecido en el artículo 14, inciso 3 de la Ley N.º 25.326. La AGENCIA DE ACCESO A LA INFORMACIÓN PÚBLICA, en su carácter de Órgano de Control de la Ley N.º 25.326, tiene la atribución de atender las denuncias y reclamos que interpongan quienes resulten afectados en sus derechos por incumplimiento de las normas vigentes en materia de protección de datos personales."*
