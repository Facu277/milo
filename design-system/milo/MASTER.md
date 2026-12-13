# Milo — Design System (MASTER)

Fuente de verdad del rediseño visual del frontend. Generado con el skill `ui-ux-pro-max`
(patrón *Funnel 3 pasos*, estilo *Minimalism & Swiss*, dials variance 6 / motion 4 / density 4)
y ajustado a la **paleta oficial de CLAUDE.md §5**, que tiene prioridad sobre la sugerida por el skill.

## 1. Principios

1. **Un paso a la vez.** Cada pantalla tiene una acción principal clara (un solo botón primario visible).
2. **Siempre sé dónde estoy.** Breadcrumb o título de sección + indicador de pasos en flujos (reserva → checkout → confirmado).
3. **Instrucciones antes que errores.** Texto de ayuda corto debajo de cada título y de cada campo; los errores se explican con qué hacer.
4. **Grande y legible.** Cuerpo 18 px en móvil y escritorio, nunca menos de 16 px (salvo metadatos 14 px, máximo 1 línea).
5. **Profesional con un toque creativo.** Base sobria (Swiss: grilla, aire, jerarquía tipográfica) + detalles de marca: formas orgánicas suaves (blobs/gradiente esmeralda→cielo) en héroes y estados vacíos, ilustraciones con íconos Lucide compuestos, micro-animaciones sutiles.

## 2. Color (paleta oficial — no cambiar los hex)

| Rol | Hex | Uso |
|---|---|---|
| Primario | `#1E293B` (slate-800) | Texto principal, header, botones secundarios oscuros |
| Acento principal | `#10B981` (emerald-500) | Marca, éxito, foco de selección. **Texto sobre él: `#1E293B`** (contraste ≥ 4.5) |
| Acento secundario | `#0EA5E9` (sky-500) | Información, links decorativos, pasos. Texto sobre él: `#1E293B` |
| Advertencia | `#F59E0B` (amber-500) | Avisos (bloqueo 10 min, 48 hs). Texto sobre él: `#1E293B` |
| Peligro | `#EF4444` (red-500) | Cancelar, eliminar. Texto sobre él: `#1E293B` o blanco solo en ≥ 18 px bold (verificar) |
| Fondo base | `#F8FAFC` | Fondo de página |
| Superficie | `#FFFFFF` | Tarjetas, paneles |

- Texto de links sobre blanco: usar tonos oscuros derivados (emerald-700 `#047857`, sky-700 `#0369A1`) — los 500 no llegan a 4.5:1 sobre blanco.
- Texto secundario: `text-primary/70` como mínimo (ya auditado, 5.52:1). Prohibido `/60` o menos para texto.
- Nunca usar el color como único indicador de estado: siempre ícono + texto (badges de estado de turno).
- Gradiente de marca (solo decorativo, nunca detrás de texto pequeño): `from-emerald-500/15 via-sky-500/10 to-transparent`.

## 3. Tipografía

- **Fuente:** Plus Jakarta Sans (variable), **autohospedada** con `@fontsource-variable/plus-jakarta-sans` (no Google Fonts CDN: evita enviar IPs a terceros — Ley 25.326 — y funciona offline). Fallback `system-ui, sans-serif`.
- Escala (móvil → ≥ md):
  - Display (héroe): 36 → 52 px, 700, `text-wrap: balance`, máx. 20ch.
  - H1: 30 → 40 px, 700.
  - H2: 24 → 30 px, 650.
  - H3: 20 → 22 px, 600.
  - Cuerpo: **18 px**, line-height 1.6, máx. 70ch por línea.
  - Etiquetas de formulario y botones: 17–18 px, 600.
  - Metadatos: 15–16 px (mínimo 14 px solo para datos secundarios de una línea).
- Recordatorio: `text-base` es un **color** en este proyecto; para tamaños usar `text-md` / `text-lg`, etc. (ver `src/index.css`).

## 4. Espaciado, forma y elevación

- Escala de espaciado 4/8: 8, 12, 16, 24, 32, 48, 64, 96 px.
- Radios: controles 12 px, tarjetas 20 px, chips/píldoras full.
- Sombras suaves: `0 1px 2px rgb(15 23 42 / .06), 0 8px 24px rgb(15 23 42 / .06)`; hover eleva levemente.
- Bordes `slate-200`; separación por aire antes que por líneas.

## 5. Componentes clave

- **Botones:** alto mínimo 48 px (táctil ≥ 44), padding horizontal 20–24 px, ícono Lucide + texto. Primario: emerald-500 con texto slate-800; Secundario: borde slate-300; Peligro: red-500. Estados hover/active/focus/disabled/cargando (spinner + texto "Guardando…").
- **Foco visible:** `outline 3px` sky-500 con offset 2 px en todo control.
- **Campos:** label visible arriba (nunca solo placeholder), ayuda debajo, error debajo con ícono, alto 52 px.
- **Indicador de pasos** (reserva): "Paso 2 de 4 · Elegí el día y horario" con barra de progreso y pasos numerados (Servicio → Prestador → Día y horario → Pago).
- **Tarjetas de negocio:** imagen/ícono de rubro, nombre grande, dirección, CTA "Reservar turno".
- **Estados vacíos:** ilustración (composición de íconos Lucide en círculo con gradiente de marca), título, una frase de ayuda y una acción.
- **Badges de estado de turno:** ícono + texto + color (PENDIENTE_PAGO amber, CONFIRMADO emerald, EN_CURSO sky, FINALIZADO slate, REPROGRAMADO sky, CANCELADO red).
- **Navegación:**
  - Header fijo simple: logo, links del rol (máx. 5), usuario/salir. Compensar alto del header.
  - Móvil (< md): barra inferior con hasta 5 destinos del rol (ícono + texto), además del menú.
  - Paneles de admin/owner: sidebar en ≥ lg, barra inferior en móvil.
  - Cada página: título H1 + una línea de instrucción ("Acá ves tus turnos. Tocá uno para ver el detalle o cancelarlo.").

## 6. Movimiento

- Transiciones 150–250 ms ease-out en hover/foco; entradas de lista con fade+translate 8 px y stagger 40 ms (CSS, sin GSAP).
- `prefers-reduced-motion: reduce` → sin animaciones no esenciales.
- No animar width/height; usar transform/opacity.

## 7. Responsive

- Mobile-first. Verificar en 375, 768, 1024 y 1440 px. Sin scroll horizontal. Contenedor máx. 1200 px.
- Tablas de admin: en móvil se convierten en tarjetas apiladas.

## 8. Anti-patrones

- Emojis como íconos. Botones solo-ícono sin `aria-label`. Texto < 14 px. Gris sobre gris.
- Hex sueltos en componentes (usar tokens de Tailwind del tema).
- Más de un botón primario por vista. Instrucciones solo en placeholders.
- Romper lo ya auditado en `docs/07_accesibilidad_frontend.md` (roving tabindex, `inert`, foco en diálogos, anuncios del contador).

## 9. Checklist antes de entregar

- [ ] Contraste ≥ 4.5:1 en texto (re-correr `npm run a11y:contraste`).
- [ ] Foco visible en todos los controles; orden de tabulación = orden visual.
- [ ] Objetivos táctiles ≥ 44×44 px.
- [ ] 375 / 768 / 1024 / 1440 sin scroll horizontal.
- [ ] `prefers-reduced-motion` respetado.
- [ ] Cada página con H1 + instrucción breve; flujos con indicador de pasos.
- [ ] `npm run build`, `npm run lint`, `npm run test` en verde.

## 8. Rediseño v1.2 (2026-12-13) — prevalece sobre §1.5, §5 y §6 donde se contradigan

- **Concepto:** la agenda es la protagonista. Las superficies se separan por borde y aire, no por sombras ni degradados; menos "kit de tarjetas" y más herramienta de trabajo.
- **Tipografía:** títulos, horarios y cifras en **Bricolage Grotesque** (autohospedada con `@fontsource-variable/bricolage-grotesque`, `font-display`); el cuerpo sigue en Plus Jakarta Sans.
- **Forma:** controles 10 px, superficies 14 px; sin blobs ni degradados de marca.
- **Íconos:** solo donde informan o son la convención: barra inferior del móvil, menú, cerrar diálogo, carga, copiar, error de campo, link externo, paso completado y cliente oculto. Fuera de botones, títulos, alertas, badges y métricas: el texto alcanza.
- **Badges:** punto de color + texto (el estado siempre se lee). **Alertas:** barra lateral de color + título.
- **Header claro** con navegación solo texto (subrayado esmeralda en la sección activa); la barra lateral de admin/owner sigue oscura.
- **Animaciones (3, todas anuladas con `prefers-reduced-motion`):**
  1. `vista-entrar`: la vista nueva entra al navegar (AppLayout, `key` = ruta).
  2. `turno-llenar`: la agenda del héroe del portal se completa turno por turno al cargar.
  3. `sello` + `trazo-check`: el turno confirmado se "sella" como Pagado tras el pago.
- **Scroll:** al navegar (PUSH/REPLACE) la página vuelve arriba; en atrás/adelante (POP) se respeta el navegador.
- **Cursor:** mano (`cursor: pointer`) en todo lo accionable (botones, radios, tabs, `summary`, `select`, archivos) desde `index.css`; `not-allowed` en lo deshabilitado. Tailwind v4 deja los `<button>` con el cursor por defecto.
- **Elegir el día:** un solo calendario mensual en línea (`CalendarioDias`), en lugar de 14 botones y un campo de fecha aparte. Muestra 60 días reservables desde hoy; los días pasados o fuera de rango se ven tachados y no son opciones. Es un radio group: flechas (día/semana), Inicio/Fin y RePág/AvPág (mes). En ≥ lg, calendario y horarios van lado a lado. No filtra por disponibilidad: para eso haría falta un endpoint de "días con horarios libres" en el backend (decisión 2026-12-13: no tocar el backend por ahora).
