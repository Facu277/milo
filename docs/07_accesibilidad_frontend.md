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
| Componente `Modal` (foco inicial, trampa de foco, Escape, retorno del foco) | `src/components/ui/Modal.test.tsx` |

Además de axe, los tests verifican comportamientos que axe no ve: foco en el primer campo inválido, `aria-describedby` con el mensaje de error, foco que vuelve al disparador al cerrar un diálogo, foco en el título tras confirmar el pago y la región `aria-live` del contador de 15 minutos.

### Limitaciones de la auditoría automática
* **Contraste de color:** jsdom no calcula estilos ni layout, así que axe **no puede evaluar** `color-contrast` (la regla se desactiva explícitamente). El contraste se calculó aparte con la fórmula de luminancia relativa de WCAG sobre la paleta de Milo (ver §2.3) y debe confirmarse en el navegador (ver §3, paso 9).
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
   * [ ] `Insert+F7` → Landmarks: aparecen *banner*, *navegación Principal*, *principal* y *información de contenido*.
   * [ ] Los botones demo se anuncian como "Entrar como Owner/Admin/Empleado/Cliente, botón" con el nombre de la persona.
   * [ ] Login con credenciales incorrectas: el error "No pudimos iniciar sesión" se anuncia sin mover el foco.
2. **Registro de cliente**
   * [ ] El checkbox de consentimiento se anuncia "no marcado" y "requerido"; el link a la Política de Privacidad avisa que abre otra pestaña (si no lo hace, anotarlo).
   * [ ] La cláusula AAIP 14/2018 se puede leer completa en modo navegación.
3. **Portal público**
   * [ ] Los servicios, prestadores, días y horarios se anuncian como "botón de opción, marcado/no marcado" dentro de su grupo ("Servicio", "Prestador", "Día", "Horario").
   * [ ] El día se anuncia empezando por el texto visible ("Hoy, …", "Lun 14/12, …").
   * [ ] La dirección del local se lee en la tarjeta del negocio y en el resumen "Tu reserva".
   * [ ] Verificar que se puede recorrer cada grupo con `Tab` (no hay navegación con flechas: ver §4).
4. **Checkout**
   * [ ] Las pestañas se anuncian "Mercado Pago, pestaña, seleccionada, 1 de 2".
   * [ ] El contador se puede leer; al bajar de 5:00 y de 1:00 NVDA anuncia el aviso sin que el usuario haga nada.
   * [ ] En Transferencia: CBU, alias, monto y referencia se leen como lista de definiciones; "Copiar CBU" anuncia "CBU copiado al portapapeles".
   * [ ] El campo de comprobante se anuncia con su etiqueta; enviar sin archivo anuncia el error.
   * [ ] "Aprobar pago": tras confirmarse, NVDA lee "¡Tu turno está confirmado!" (el foco está en el título).
   * [ ] Dejar vencer el contador: se vuelve al selector y se anuncia el aviso "Se venció el tiempo para pagar".
5. **Mis turnos (cliente)**
   * [ ] Las secciones ("Requieren tu decisión", "Próximos", "Historial") aparecen como títulos `H2`.
   * [ ] Con menos de 48 hs, "Reprogramar" se anuncia "no disponible" junto con el aviso de no devolución.
   * [ ] El modal de cancelación: el foco entra al diálogo, `Tab` no sale de él, `Escape` lo cierra y el foco vuelve al botón que lo abrió.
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
   * [ ] Las tablas de servicios se leen con encabezados de columna (`Ctrl+Alt+flechas`).
   * [ ] Los botones de ícono de las franjas se anuncian "Editar franja de Lunes 09:00" / "Eliminar franja de …".
9. **Contraste y zoom (sin lector, en el navegador)**
   * [ ] Correr la extensión **axe DevTools** o **Lighthouse → Accesibilidad** en cada pantalla: la regla de contraste que jsdom no puede evaluar debe pasar.
   * [ ] Zoom al 200 % y ancho de 320 px: no hay pérdida de contenido ni scroll horizontal (salvo tablas).
   * [ ] El foco es siempre visible (contorno `secondary-strong`).

---

## 4. Pendientes conocidos (no resueltos en esta iteración)
* **Eliminar franja de agenda no pide confirmación** (admin y empleado): un clic en el ícono borra la franja. Los demás destructivos (baja de servicio, cancelaciones, supresión) sí confirman. Desactivar un servicio o un integrante tampoco confirma, pero es reversible.
* **Grupos de opciones** (servicio, prestador, día, horario) usan `role="radio"` sobre botones: cada opción es un tab stop y no hay navegación con flechas como en el patrón *radio group* de ARIA APG. Funciona con teclado, pero conviene implementar *roving tabindex*.
* **Pestañas del checkout:** sin navegación con flechas (las dos pestañas son tab stops). Funciona, pero no es el patrón APG completo.
* **Fondo de los diálogos:** se usa `aria-modal="true"`; no se aplica `inert` al resto de la página. Verificar en la pasada con NVDA que el modo navegación no lea el contenido de fondo.
* **Link a la Política de Privacidad con `target="_blank"`** (en el consentimiento): no avisa que abre una pestaña nueva.
* **Tiempo límite del checkout (WCAG 2.2.1):** los 15 minutos son una regla de negocio y no se pueden extender; el aviso a 5 y 1 minuto mitiga, pero conviene documentarlo en la política de accesibilidad.
