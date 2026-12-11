# 07. Accesibilidad del Frontend (WCAG 2.2 AA) — Checklist

Objetivo: que la SPA de Milo se pueda usar con teclado y con lector de pantalla, y que cumpla **WCAG 2.2 nivel AA**. La verificación tiene dos partes: una **auditoría automática** que corre en cada `npm run test` y una **pasada manual con NVDA** que no se puede automatizar.

---

## 1. Qué está automatizado

### Herramienta
* **`axe-core`** (devDependency) ejecutado desde Vitest + jsdom. Helper: `frontend/src/test/axe.ts` (`expectSinViolaciones()`).
* Reglas: etiquetas `wcag2a`, `wcag2aa`, `wcag21a`, `wcag21aa`, `wcag22aa` y `best-practice`. Cualquier violación hace fallar el test con el detalle de la regla y del nodo.
* Las vistas se montan dentro de un `<main>` (igual que en `AppLayout`) para que los landmarks se evalúen como en la app real.

### Pantallas auditadas

| Pantalla | Test |
|---|---|
| Login + selector rápido de rol demo, dentro del layout (skip link, `nav`, `main`, `footer`) | `src/test/accesibilidad.test.tsx` |
| Registro de cliente (consentimiento Ley 25.326, con y sin errores) | `src/test/accesibilidad.test.tsx` |
| Portal público: listado de negocios | `src/test/accesibilidad.test.tsx` |
| Portal público: servicio → prestador → día → horario elegido | `src/test/accesibilidad.test.tsx` |
| Checkout: panel Mercado Pago, panel transferencia (CBU/alias/copiar/comprobante), confirmación | `src/test/accesibilidad.test.tsx` |
| Mis turnos (confirmado, pendiente de pago, cancelado por emergencia) | `src/test/accesibilidad.test.tsx` |
| Privacidad / ARCO (acceso, rectificación, supresión y su modal) | `src/test/accesibilidad.test.tsx` |
| Bandeja de emails simulados (cliente, admin con "Simular disparo recordatorio 48 hs", vacía) | `src/test/accesibilidad.test.tsx` |
| Admin: modal de servicio | `src/features/admin/AdminServiciosPage.test.tsx` |
| Admin: modal de integrante del equipo | `src/features/admin/AdminEmpleadosPage.test.tsx` |
| Admin: formulario de franja de agenda (modo flexible) | `src/features/admin/AdminAgendasPage.test.tsx` |
| Componente `Modal` (foco inicial, trampa de foco, Escape, retorno del foco, fondo `inert`, diálogos apilados, disparador eliminado) | `src/components/ui/Modal.test.tsx` |
| Hook `useNavegacionRoving` (un tab stop por grupo, flechas con vuelta, Home/End, opciones deshabilitadas, orientación horizontal) | `src/lib/useNavegacionRoving.test.tsx` |
| Portal: grupos Servicio / Prestador / Día / Horario con flechas; foco en el aviso al volver de un checkout vencido | `src/features/publico/ReservarPage.test.tsx` |
| Checkout: pestañas con flechas, Home/End y salto de "Transferencia" deshabilitada (409) | `src/features/checkout/CheckoutPage.test.tsx` |
| Contador: aviso inicial "Tenés 15 minutos…", umbrales de 5 y 1 minuto, vencimiento | `src/components/ui/CuentaRegresiva.test.tsx` |
| Confirmaciones: eliminar franja (admin y empleado), desactivar servicio, desactivar integrante | `src/features/admin/*.test.tsx`, `src/features/empleado/EmpleadoDisponibilidadPage.test.tsx` |
| Link a la Política de Privacidad en pestaña nueva (aviso + `rel`) | `src/features/auth/RegistroClientePage.test.tsx` |
| `Stepper` de la reserva ("Paso N de 4", `aria-current="step"`, completados y paso actual en texto para lectores) | `src/components/ui/Stepper.test.tsx` |
| Barra inferior móvil "Accesos rápidos" (máximo 5 destinos, `aria-current="page"` en el activo) | `src/components/layout/NavegacionInferior.test.tsx` |
| `PageHeader` (un único `H1` con instrucción asociada) | `src/components/ui/PageHeader.test.tsx` |
| Layout: landmarks, botón "Menú" del admin (`aria-expanded`, `Escape` cierra y devuelve el foco) | `src/components/layout/AppLayout.test.tsx` |

Además de axe, los tests verifican comportamientos que axe no ve: foco en el primer campo inválido, `aria-describedby` con el mensaje de error, foco que vuelve al disparador al cerrar un diálogo, foco en el título tras confirmar el pago y la región `aria-live` del contador de 15 minutos.

### Contraste en navegador real
jsdom no calcula estilos ni layout, así que en `npm run test` axe **no puede evaluar** `color-contrast` (la regla está desactivada en `src/test/axe.ts`). El contraste se audita aparte en un **Chrome headless real** con `npm run a11y:contraste` (`frontend/scripts/contraste-navegador.mjs`): sin dependencias nuevas, habla el Chrome DevTools Protocol con el `WebSocket` nativo de Node, inyecta el `axe-core` del proyecto, entra con el selector de rol demo y recorre las pantallas de cada rol. Resultados en §2.6.

```bash
cd backend && SERVER_PORT=8081 mvn spring-boot:run          # perfil dev (seed docs/05)
cd frontend && VITE_API_URL=http://localhost:8081 npm run build
npx vite preview --port 5173 --strictPort                   # 5173: origen permitido por CORS en dev
npm run a11y:contraste -- --app http://localhost:5173       # --chrome <ruta> si no lo encuentra
```

El script inicia un checkout con la cuenta demo de cliente: deja un turno `PENDIENTE_PAGO` que el scheduler libera a los 15 minutos.

### Limitaciones de la auditoría automática
* **Contraste:** solo en el navegador real (ver arriba), sobre el estado en reposo de cada pantalla a 1280×900 (en el rediseño también se corrió a 375 px, §2.8); no cubre `:hover` ni el contorno de foco (se verifica a mano, §3 paso 9).
* **Interior de iframes:** el cuerpo de los emails simulados se muestra en un `<iframe sandbox="">` con HTML sanitizado; axe no puede inyectarse ahí. Sí se audita el `<iframe>` en sí (título accesible).
* axe detecta aproximadamente un tercio de los problemas de accesibilidad: **no reemplaza** la pasada manual con lector de pantalla.

---

## 2. Qué se corrigió

### 2.1 Foco y diálogos
* **`Modal`: el foco saltaba mientras se tipeaba.** El efecto que maneja el foco dependía de `onCerrar`; como casi todas las pantallas pasan una función inline, cada render del padre devolvía el foco al disparador y lo reubicaba en el primer campo. Caso real: en *Mis datos → Suprimir mis datos*, al escribir la contraseña el foco saltaba al checkbox después de la primera tecla. Ahora `onCerrar` se guarda en una ref y el efecto depende solo de `abierto`.
* **`Modal`: trampa de foco.** `Tab` y `Shift+Tab` ciclan dentro del diálogo (antes el foco podía irse a la página de fondo).
* **Checkout:** al aprobarse el pago, el foco pasa al título "¡Tu turno está confirmado!" (antes quedaba en el `<body>` porque los botones de pago desaparecen).
* **Formularios ABM del admin:** al rechazar el envío por validación, el foco va al primer campo inválido, que anuncia su etiqueta y el mensaje de error (`aria-invalid` + `aria-describedby`).

### 2.2 Roles, nombres y regiones vivas
* **Checkout:** las pestañas *Mercado Pago / Transferencia* ahora tienen `id` y `aria-controls`, y el panel `role="tabpanel"` está rotulado por su pestaña (`aria-labelledby`). `role="tabpanel"` no está permitido sobre `<form>`: el formulario de transferencia quedó envuelto en un `<div role="tabpanel">`.
* **Contador de 15 minutos:** el `role="timer"` no se anuncia solo. Se agregó una región `aria-live="assertive"` que avisa únicamente al cruzar los umbrales de **5 minutos** y **1 minuto** (no interrumpe cada segundo).
* **Selector de día (portal y reprogramación):** el nombre accesible ("lunes, 14 de diciembre de 2026") no contenía el texto visible ("Hoy", "Lun 14/12"), lo que rompe el control por voz (WCAG 2.5.3 *Label in Name*). Ahora es "Hoy, jueves 11 de diciembre de 2026".
* **Bandeja de emails:** el resultado de "Simular disparo recordatorio 48 hs" se escribe en una región `role="status"` que existe desde el inicio (si la región se inserta junto con el texto, NVDA puede no anunciarlo). La paginación ("Página X de Y") es `aria-live="polite"`.
* **Agendas:** los títulos de cada día eran `<h3>` directamente bajo el `<h1>` (salto de nivel, regla `heading-order`); ahora son `<h2>`.

### 2.3 Contraste con la paleta de Milo
Cálculo de contraste (fórmula WCAG) sobre blanco y sobre el fondo base `#F8FAFC`:

| Combinación | Antes | Después | AA texto normal (4,5:1) |
|---|---|---|---|
| Texto secundario `text-primary/60` → `text-primary/70` | 4,06:1 | 5,52:1 (5,40:1 sobre base) | Cumple |
| Placeholder `placeholder:text-primary/40` → `/70` | 2,35:1 | 5,52:1 | Cumple |
| Badge de advertencia (`text-warning-strong` sobre `bg-warning/15` → `/10`) | 4,48:1 | 4,65:1 | Cumple |
| Texto sobre botón `accent` (`text-primary` sobre `#10B981`) | 5,77:1 | — | Cumple |
| Contador (`text-primary` sobre `#F59E0B`) | 6,81:1 | — | Cumple |
| Botón peligro (blanco sobre `danger-strong #B91C1C`) | 6,47:1 | — | Cumple |
| Links (`secondary-strong #0369A1` sobre blanco) | 5,93:1 | — | Cumple |

Regla para el código nuevo (documentada en `src/index.css`): el texto secundario usa **como mínimo `text-primary/70`**; `/40` y `/50` solo para íconos decorativos con `aria-hidden`.

### 2.4 Bugs funcionales encontrados con los tests de los ABM
* **Monto ARS mal interpretado:** en el formulario de servicio, "15.000" (formato argentino) se enviaba como **15** y "15.000,50" como `null`. Nuevo `parsearMontoArs()` en `src/lib/format.ts` (punto de miles, coma decimal).
* **Sin validación del lado del cliente** en servicio y equipo (un monto vacío viajaba como `0`). Nuevas validaciones en `src/features/admin/validacion.ts` que replican los DTOs del backend (nombre, monto > 0 con hasta 10 enteros y 2 decimales, duración 1–720 y obligatoria si `duracionDefinidaPorAdmin = true`, email, contraseña 8–72, teléfono; en franjas: horas obligatorias, fin > inicio, intervalo 0–240, servicio y duración 1–720 obligatorios en modo flexible).
* **Franja con duración fija:** al editar, se reenviaba una `duracionPersonalizadaMinutos` vieja aunque el campo estaba deshabilitado; ahora viaja `null`.

### 2.5 Pendientes de la iteración anterior, resueltos

* **Confirmación antes de eliminar una franja** (admin en *Agendas* y empleado en *Mi disponibilidad*): diálogo "Eliminar franja" con día, horario y prestador (`ConfirmarEliminarFranja`). El foco inicial va a *Cancelar* (la opción segura); si el backend rechaza, el error se muestra dentro del diálogo, que sigue abierto. La mutación termina recién cuando la lista se volvió a pedir, así el diálogo se cierra con la fila ya fuera del DOM y el foco pasa al `<main>` en lugar de perderse. Por consistencia también confirman **Desactivar servicio** y **Desactivar integrante** (reversibles; *Activar* no pide confirmación). Componente genérico: `components/ui/ModalConfirmacion.tsx`.
* **Grupos de opciones con *roving tabindex*** (patrón *Radio Group* de ARIA APG): hook reutilizable `src/lib/useNavegacionRoving.ts`, aplicado a Servicio, Prestador, Día y Horario (portal y reprogramación). Cada grupo es **un solo tab stop** (la opción marcada o, si no hay, la primera habilitada); las cuatro flechas mueven el foco y seleccionan, con vuelta; `Home`/`End` van a la primera/última; las opciones deshabilitadas se saltean; `Espacio`/`Enter` siguen funcionando. Al elegir horario con flechas no se hace scroll al resumen (alejaría la opción enfocada).
* **Pestañas del checkout** (patrón *Tabs* de ARIA APG, activación automática): mismo hook en orientación horizontal (`aria-orientation="horizontal"`), un solo tab stop, `←`/`→` con vuelta, `Home`/`End`. Con el 409 `TRANSFERENCIA_NO_DISPONIBLE`, *Transferencia* queda deshabilitada y se saltea; si tenía el foco, el foco pasa a *Mercado Pago*.
* **Fondo de los diálogos inerte:** `Modal` se monta en un portal sobre `<body>` y, mientras está abierto, todos los demás hijos de `<body>` (la raíz `#root` incluida) reciben `inert` (`components/ui/fondoInerte.ts`). Con diálogos apilados el de abajo también queda inerte y solo el de arriba atiende `Escape` y la trampa de foco. Al cerrar se restaura solo lo que marcó la pila (lo que ya era inerte sigue igual) y el foco vuelve al disparador; si el disparador ya no existe, va al `<main>` (`tabIndex=-1`, también destino del skip link).
* **Link a la Política de Privacidad con `target="_blank"`** (consentimiento Ley 25.326): texto para lectores "(se abre en una pestaña nueva)" + ícono `ExternalLink` con `aria-hidden`, y `rel="noopener noreferrer"` (antes faltaba). Nombre accesible: "Política de Privacidad (se abre en una pestaña nueva)" (empieza con el texto visible, WCAG 2.5.3). Era el único `target="_blank"` de la app; un test verifica que ninguno quede sin aviso ni `rel`.
* **Tiempo límite del checkout (WCAG 2.2.1):** ver §2.7.

### 2.6 Contraste en navegador real (Chrome headless)

Chrome 158 headless, 1280×900, axe-core 4.14 con la regla `color-contrast` (`npm run a11y:contraste`), backend `dev` con el seed de docs/05, app construida servida con `vite preview`. Recorrido con el selector de rol demo (Cliente → Admin → Empleado → Owner). Los diálogos se auditan con el fondo `inert`, por eso cuentan pocos nodos.

**Primera corrida: 3 violaciones reales**, corregidas sin tocar los hex de la marca:

| Hallazgo | Antes | Corrección | Después |
|---|---|---|---|
| **Total a pagar** del resumen del turno (checkout, ambas pestañas): la clase `text-base` se resolvía como **color** `#F8FAFC` (existe el token `base`) en lugar de tamaño de fuente: el monto era casi invisible | 1,04:1 | Nuevo tamaño `text-md` (16 px) en `@theme`; `text-base` queda prohibido como tamaño (comentado en `src/index.css`). Mismo arreglo en los botones `lg` (ahora sí toman 16 px) y en las leyendas de *Registrá tu negocio* | 14,6:1 (`primary` sobre blanco) |
| Detalle del **horario elegido** ("2 disponibles" / "50 min") con `text-primary/70` sobre el fondo `accent` | 3,4:1 | Con la opción marcada el detalle usa `text-primary` | 5,8:1 |

**Corrida final:** 25 pantallas, **0 violaciones**, 0 nodos "a revisar".

**Corrida tras el rediseño visual (§2.8), contra `npm run dev`:** la primera dio **1 violación**: el badge verde (*Confirmado*) dentro del email seleccionado de la bandeja mezclaba su fondo `accent/15` semitransparente con el celeste de la fila: `#047857` sobre `#C7EDEA` = **4,36:1**. Se reemplazaron los tintes semitransparentes de badges y chips con texto por tokens **opacos** (`--color-*-suave` en `src/index.css`, mismos valores que el tinte sobre blanco), así el contraste no depende del fondo del contenedor. También se quitaron 5 nodos "a revisar" (degradado detrás de texto en el login, tarjetas de métricas superpuestas). **Corrida final: 25 pantallas, 0 violaciones, 0 a revisar**; la tabla de abajo tiene los nodos de esta corrida.

| Pantalla | Ruta | Nodos OK | Violaciones | A revisar |
|---|---|---|---|---|
| Login + selector de rol demo | `/login` | 35 | 0 | 0 |
| Registro de cliente (consentimiento, link en pestaña nueva) | `/registro` | 29 | 0 | 0 |
| Registro de cliente con errores de validación | `/registro` | 30 | 0 | 0 |
| Política de Privacidad | `/politica-de-privacidad` | 23 | 0 | 0 |
| Portal público: negocios | `/` | 36 | 0 | 0 |
| Reserva: servicio → prestador → día → horario elegidos | `/negocios/:id?…` | 100 | 0 | 0 |
| Checkout: pestaña Mercado Pago (contador 15:00) | `/checkout/:id` | 48 | 0 | 0 |
| Checkout: pestaña Transferencia (CBU, alias, copiar, comprobante) | `/checkout/:id` | 67 | 0 | 0 |
| Mis turnos (cliente) | `/mis-turnos` | 117 | 0 | 0 |
| Privacidad / ARCO | `/privacidad` | 61 | 0 | 0 |
| Privacidad: modal de supresión | `/privacidad` | 7 | 0 | 0 |
| Bandeja de emails simulados (cliente, con detalle) | `/bandeja` | 32 | 0 | 0 |
| Admin: métricas | `/admin` | 130 | 0 | 0 |
| Admin: servicios | `/admin/servicios` | 49 | 0 | 0 |
| Admin: modal de servicio | `/admin/servicios` | 15 | 0 | 0 |
| Admin: confirmación "Desactivar el servicio" | `/admin/servicios` | 4 | 0 | 0 |
| Admin: equipo | `/admin/empleados` | 47 | 0 | 0 |
| Admin: agendas | `/admin/agendas` | 63 | 0 | 0 |
| Admin: confirmación "Eliminar franja" | `/admin/agendas` | 5 | 0 | 0 |
| Admin: turnos | `/admin/turnos` | 55 | 0 | 0 |
| Bandeja de emails simulados (admin) | `/bandeja` | 22 | 0 | 0 |
| Empleado: agenda | `/empleado` | 24 | 0 | 0 |
| Empleado: disponibilidad | `/empleado/disponibilidad` | 32 | 0 | 0 |
| Owner: métricas globales | `/owner` | 57 | 0 | 0 |
| Owner: negocios | `/owner/negocios` | 43 | 0 | 0 |

No cubierto por la auditoría automática: estados `:hover`, contorno de foco, el aviso "Este negocio solo acepta Mercado Pago" y la vista de checkout vencido (usan los mismos estilos de `Alert` ya auditados en otras pantallas). Se revisan en la pasada manual (§3 paso 9).

### 2.8 Rediseño visual (`design-system/milo/MASTER.md`)

Cambio de estilos y layout; la lógica de foco, diálogos, roving tabindex y anuncios del contador quedó igual (sus tests no se tocaron y pasan).

* **Tipografía y tamaños:** Plus Jakarta Sans autohospedada (`@fontsource-variable`, sin CDN). Texto de cuerpo de **18 px**; la escala `text-*` de Tailwind se redefinió en `@theme` (xs = 14 px, sm = 16 px, md = 18 px). Controles y botones de al menos **48 px** de alto (`sm` = 44 px), por encima del objetivo táctil de WCAG 2.5.8.
* **Foco:** contorno de **3 px** `secondary-strong` (sky-700) con separación de 2 px sobre fondos claros; en el encabezado oscuro (clase `.sobre-oscuro`) se usa `secondary` (sky-500), porque sky-700 sobre `primary` no llega a 3:1 y sky-500 sobre blanco tampoco.
* **Landmarks:** sigue habiendo un solo `<nav aria-label="Principal">`. En Admin y Owner, desde `lg` ese mismo elemento se muestra como **barra lateral fija**; debajo de `lg`, el Admin (que tiene más de 5 destinos) lo abre con el botón **"Menú"** (`aria-expanded`, `aria-controls`; `Escape` lo cierra y devuelve el foco al botón). Debajo de `md` (o `lg` para Admin/Owner) se suma una barra inferior fija **`<nav aria-label="Accesos rápidos">`** con hasta 5 destinos y `aria-current="page"` en el activo; el `<body>` compensa su alto para que no tape contenido.
* **Encabezado de página:** cada pantalla tiene un único `H1` (`PageHeader`) con una instrucción corta debajo.
* **Stepper de la reserva:** `role="group"` con nombre "Pasos de la reserva"; texto visible "Paso N de 4 · instrucción"; lista ordenada con `aria-current="step"` y "(completado)"/"(paso actual)" solo para lectores. La barra de progreso es decorativa (`aria-hidden`).
* **Tablas que se apilan en móvil** (`.tabla-apilada`: servicios, turnos, negocios del owner, historial de clientes): debajo de 768 px cada fila se ve como tarjeta y la etiqueta de columna sale de `data-etiqueta` vía `::before`. Como `display` distinto de `table` borra la semántica en algunos navegadores, las tablas declaran **roles explícitos** (`table`, `rowgroup`, `row`, `columnheader`, `cell`), así los lectores siguen anunciando filas y columnas.
* **Badges de estado:** ícono decorativo **y** texto (el color nunca es la única señal). *Finalizado* pasó a tono neutro y *Reprogramado* a celeste.
* **Asterisco de obligatorio:** ahora `aria-hidden`; el carácter obligatorio lo anuncia `required` en el control (antes NVDA leía "asterisco").
* **Movimiento:** las animaciones de entrada (220 ms) y la barra del stepper usan `transform`/`opacity` y se anulan con `prefers-reduced-motion`.
* **Responsive:** recorrido de 20 pantallas a 375, 768, 1024 y 1440 px en Chrome headless: **sin scroll horizontal** en ninguna (incluidas las tablas, que ahora se apilan), y `color-contrast` de axe en 0 también a 375 px.

### 2.7 Tiempo límite del checkout y WCAG 2.2.1 (*Timing Adjustable*)

* **Política:** el bloqueo de **15 minutos** es una regla de negocio (CLAUDE.md §5, docs/02) y **no se extiende ni se desactiva**. Encaja en la excepción **"esencial"** de WCAG 2.2.1: el horario es un recurso escaso que se retiene en exclusiva para un cliente mientras paga; permitir extenderlo sin límite bloquearía el turno para el resto de los clientes y habilitaría el acaparamiento de agendas (por eso además existe el límite de reservas pendientes por cliente). Es el mismo criterio que la excepción de WCAG para reservas de entradas o asientos con tiempo de retención.
* **Mitigaciones implementadas:**
  * El límite se **informa antes** de empezar ("Al continuar, el horario queda reservado por 15 minutos…" en *Tu reserva*) y **al empezar**: una región `aria-live="polite"` anuncia "Tenés 15 minutos para completar el pago. Te avisamos cuando queden 5 minutos y 1 minuto." Se llena 500 ms después de montarse (si el texto llega junto con la región, NVDA no lo anuncia) y no cambia con el contador.
  * Avisos `aria-live="assertive"` al cruzar **5 minutos** y **1 minuto**, y "Se venció el tiempo para pagar." al llegar a 00:00. El tiempo se calcula siempre desde `bloqueoExpiraEn` del backend.
  * Al **vencer**, se vuelve al selector del mismo negocio con el mismo servicio y día ya elegidos; el aviso "Se venció el tiempo para pagar" es `role="alert"` y **recibe el foco**. Si el backend informa el vencimiento (422 `BLOQUEO_EXPIRADO` o turno cancelado por `SISTEMA_EXPIRACION`), la vista de vencido enfoca el aviso y ofrece "Elegir un horario nuevo en {negocio}".
* **Por qué no se ofrece "reintentar el mismo horario":** hoy el backend no lo permite de forma confiable. La disponibilidad ya muestra libre un slot con el bloqueo vencido, pero el índice único `uk_turnos_slot_activo` rechaza una nueva reserva del mismo empleado/fecha/hora (409) hasta que `LiberacionBloqueosScheduler` (cada 60 s) cancela el turno vencido. Queda reportado al backend; mientras tanto la UI solo ofrece volver al selector con el servicio y el día ya elegidos.

---

## 3. Pasada manual con NVDA (Windows) — paso a paso

### Preparación
1. Instalar **NVDA** (nvaccess.org) y usar **Firefox** o **Chrome** actualizados.
2. Levantar backend (perfil `dev`, con seed) y frontend (`cd frontend && npm run dev`), abrir `http://localhost:5173`.
3. Atajos útiles: `Insert+Espacio` (modo foco/navegación), `H` / `Shift+H` (títulos), `D` (landmarks), `F` (campos), `B` (botones), `Insert+F7` (lista de elementos), `Insert+B` (leer ventana), `Ctrl` (silenciar).
4. Hacer toda la pasada **sin mouse**. Anotar cada problema con pantalla, paso, qué se anunció y qué se esperaba.

### Recorrido
1. **Layout y login**
   * [ ] Al cargar, el primer `Tab` muestra y anuncia "Saltar al contenido"; al activarlo, el foco/lectura sigue en el `main`.
   * [ ] `Insert+F7` → Landmarks: aparecen *banner*, *navegación Principal*, *principal* y *información de contenido*; con la ventana angosta (menos de 768 px) también *navegación Accesos rápidos*, con el destino actual anunciado como "actual".
   * [ ] (Admin, ventana menor a 1024 px) "Menú" se anuncia "contraído/expandido"; `Escape` lo cierra y el foco vuelve al botón.
   * [ ] Cada pantalla tiene un solo título de nivel 1 (`1` en modo navegación) seguido de la instrucción.
   * [ ] Los botones demo se anuncian como "Entrar como Owner/Admin/Empleado/Cliente, botón" con el nombre de la persona.
   * [ ] Login con credenciales incorrectas: el error "No pudimos iniciar sesión" se anuncia sin mover el foco.
2. **Registro de cliente**
   * [ ] El checkbox de consentimiento se anuncia "no marcado" y "requerido".
   * [ ] El link se anuncia "Política de Privacidad (se abre en una pestaña nueva), enlace" y efectivamente abre otra pestaña.
   * [ ] La cláusula AAIP 14/2018 se puede leer completa en modo navegación.
3. **Portal público**
   * [ ] Los servicios, prestadores, días y horarios se anuncian como "botón de opción, marcado/no marcado" dentro de su grupo ("Servicio", "Prestador", "Día", "Horario").
   * [ ] El día se anuncia empezando por el texto visible ("Hoy, …", "Lun 14/12, …").
   * [ ] La dirección del local se lee en la tarjeta del negocio y en el resumen "Tu reserva".
   * [ ] Cada grupo es **un solo** `Tab`: se entra en la opción marcada (o la primera si no hay) y el siguiente `Tab` pasa al grupo siguiente.
   * [ ] En modo foco, las flechas mueven **y marcan** la opción (con vuelta al principio/final); `Inicio`/`Fin` van a la primera/última. NVDA anuncia cada opción con "marcado" y su posición ("3 de 14").
   * [ ] Al cambiar de día con flechas, los horarios se actualizan y el foco sigue en el día.
   * [ ] El grupo "Pasos de la reserva" anuncia "Paso N de 4" y el paso actual como "paso actual"; los anteriores, "(completado)".
4. **Checkout**
   * [ ] Al entrar, NVDA anuncia (sin interrumpir el título) "Tenés 15 minutos para completar el pago. Te avisamos cuando queden 5 minutos y 1 minuto."
   * [ ] Las pestañas se anuncian "Mercado Pago, pestaña, seleccionada, 1 de 2". Son un solo `Tab`; `←`/`→` cambian de pestaña (con vuelta) y muestran el panel; `Inicio`/`Fin` también.
   * [ ] En un negocio sin CBU/alias: "Transferencia" se anuncia "no disponible", las flechas la saltean y el foco no se pierde.
   * [ ] El contador se puede leer; al bajar de 5:00 y de 1:00 NVDA anuncia el aviso sin que el usuario haga nada.
   * [ ] En Transferencia: CBU, alias, monto y referencia se leen como lista de definiciones; "Copiar CBU" anuncia "CBU copiado al portapapeles".
   * [ ] El campo de comprobante se anuncia con su etiqueta; enviar sin archivo anuncia el error.
   * [ ] "Aprobar pago": tras confirmarse, NVDA lee "¡Tu turno está confirmado!" (el foco está en el título).
   * [ ] Dejar vencer el contador: NVDA anuncia "Se venció el tiempo para pagar", se vuelve al selector con el mismo servicio y día elegidos y el foco queda en el aviso (que se lee completo).
5. **Mis turnos (cliente)**
   * [ ] Las secciones ("Requieren tu decisión", "Próximos", "Historial") aparecen como títulos `H2`.
   * [ ] Con menos de 48 hs, "Reprogramar" se anuncia "no disponible" junto con el aviso de no devolución.
   * [ ] El modal de cancelación: el foco entra al diálogo, `Tab` no sale de él, `Escape` lo cierra y el foco vuelve al botón que lo abrió.
   * [ ] Con el diálogo abierto, en **modo navegación** (flechas, `H`, `D`, `Insert+F7`) **no** se puede leer el contenido de fondo: solo el diálogo (fondo con `inert`).
6. **Privacidad / ARCO**
   * [ ] Rectificar: al cambiar el email aparece "Contraseña actual"; el error de contraseña se anuncia en el campo.
   * [ ] Suprimir: el diálogo se anuncia con su título; se puede escribir la contraseña completa sin que el foco salte; el botón final está deshabilitado hasta marcar la confirmación.
   * [ ] "Exportar (JSON)" descarga el archivo y no deja el foco perdido.
7. **Bandeja de emails simulados**
   * [ ] La lista se anuncia como "lista Emails" y el email seleccionado como "actual".
   * [ ] El iframe del cuerpo se anuncia como "marco, Contenido del email: …" y su contenido se puede leer (entrar con flechas en modo navegación).
   * [ ] Los botones del email (*Reprogramar*, *Cancelar*, *Reprogramar sin cargo*, *Cancelar y recibir reembolso del 100%*) navegan al flujo correcto.
   * [ ] (Admin) "Simular disparo recordatorio 48 hs" anuncia el resultado ("Ventana evaluada: …").
   * [ ] "Siguiente/Anterior" anuncian la nueva página.
8. **Paneles del admin (servicios, equipo, agendas)**
   * [ ] Guardar con campos vacíos: el foco va al primer campo inválido y NVDA lee etiqueta + "inválido" + mensaje.
   * [ ] Un error del backend (p. ej. email ya registrado, franja superpuesta) se anuncia como alerta.
   * [ ] Las tablas de servicios se leen con encabezados de columna (`Ctrl+Alt+flechas`), también con la ventana angosta, donde se ven apiladas como tarjetas (roles explícitos).
   * [ ] Los botones de ícono de las franjas se anuncian "Editar franja de Lunes 09:00" / "Eliminar franja de …".
   * [ ] "Eliminar franja" abre el diálogo de confirmación con día, horario y prestador; el foco arranca en "Cancelar". Al confirmar, el foco queda en el contenido principal (no en el `<body>`). Lo mismo desde *Mi disponibilidad* (empleado).
   * [ ] "Desactivar" (servicio o integrante) pide confirmación; "Activar" no.
9. **Contraste y zoom (sin lector, en el navegador)**
   * [ ] El contraste en reposo ya pasó en Chrome real (§2.6). Revisar a ojo los estados `:hover`, el aviso "Este negocio solo acepta Mercado Pago" y la vista de checkout vencido; ante la duda, **axe DevTools** o **Lighthouse → Accesibilidad**.
   * [ ] Zoom al 200 % y ancho de 320 px: no hay pérdida de contenido ni scroll horizontal (las tablas se apilan).
   * [ ] El foco es siempre visible (contorno de 3 px `secondary-strong`; `secondary` en el encabezado oscuro).
   * [ ] La barra inferior móvil no tapa el último botón ni el pie de página.

---

## 4. Pendientes conocidos

* **Pasada manual con NVDA** (§3): es lo único que queda abierto. No se puede automatizar; hay que hacerla con el recorrido de §3 y anotar cada hallazgo (pantalla, paso, qué se anunció, qué se esperaba). Puntos a mirar con más atención porque los tests no los cubren: que el modo navegación no lea el fondo de los diálogos (`inert`), el anuncio inicial y los umbrales del contador, y que NVDA anuncie la posición ("3 de 14") en los grupos con flechas.

Todos los pendientes anteriores se resolvieron en esta iteración (ver §2.5–§2.7).
