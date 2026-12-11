# 04. Cumplimiento Normativo: Ley N.º 25.326 de Protección de Datos Personales (Argentina)

Dado que **Milo** opera en la República Argentina y recolecta datos personales identificatorios y transaccionales de clientes, empleados y dueños de negocios, el diseño del sistema implementa los principios de la **Ley Nacional N.º 25.326** y su Decreto Reglamentario N.º 1558/2001.

---

## 1. Principios Aplicados en la Arquitectura

1. **Consentimiento Libre, Expreso e Informado (Art. 5):**
   * Todo formulario de alta (registro de Negocio y registro de Cliente) exige marcar un checkbox obligatorio no pre-marcado (`aceptoLey25326 = true`) aceptando la Política de Privacidad.
   * El backend rechaza con `400 Bad Request` cualquier intento de registro sin consentimiento expreso y guarda `fecha_consentimiento` (en `clientes` para clientes y en `negocios` para el alta de negocio).
2. **Calidad y Minimización de Datos (Art. 4):**
   * Solo se solicitan datos estrictamente necesarios (`nombre_completo`, `email`, `telefono`, `dni` opcional). No se almacenan datos sensibles.
3. **Finalidad y Confidencialidad Multi-Tenant (Arts. 4 y 10):**
   * Los datos de clientes que reservan en un negocio solo son accesibles para ese comercio. Queda prohibido cruzar carteras entre distintos negocios del SaaS.
   * Implementación: la tabla `cliente_negocio` vincula cada cliente solo con los negocios donde confirmó turnos; las consultas de cartera del `ADMIN` se filtran siempre por ese vínculo y su `negocio_id`.
4. **Seguridad de la Información (Art. 9):**
   * Contraseñas hasheadas con `BCryptPasswordEncoder`, tokens JWT firmados, aislamiento por `negocio_id` en repositorios JPA y control de acceso por rol (`@PreAuthorize`).
5. **Ejercicio de Derechos ARCO (Arts. 14 y 16 — Acceso, Rectificación, Actualización y Supresión):**
   * Endpoints dedicados para el Cliente (`/api/v1/clientes/me/privacidad`):
     * `GET /exportar`: Devuelve un JSON estructurado con todos sus datos personales y reservas.
     * `PATCH /rectificar`: Actualiza nombre, teléfono o email.
     * `DELETE /suprimir`: Ejecuta **anonimización irreversible** de datos personales (`nombre_completo = "Usuario Anonimizado"`, `email = "anon_<uuid>@milo.local"`, `telefono = "0000000000"`, `dni = null`, `anonimizado = true`) preservando únicamente los registros contables disociados de turnos abonados.

---

## 2. Cláusula Legal Obligatoria (Disposición AAIP N.º 14/2018)

Visible en el pie de los formularios de registro y en la vista de Privacidad:

> *"El titular de los datos personales tiene la facultad de ejercer el derecho de acceso a los mismos en forma gratuita a intervalos no inferiores a seis meses, salvo que se acredite un interés legítimo al efecto conforme lo establecido en el artículo 14, inciso 3 de la Ley N.º 25.326. La AGENCIA DE ACCESO A LA INFORMACIÓN PÚBLICA, en su carácter de Órgano de Control de la Ley N.º 25.326, tiene la atribución de atender las denuncias y reclamos que interpongan quienes resulten afectados en sus derechos por incumplimiento de las normas vigentes en materia de protección de datos personales."*
