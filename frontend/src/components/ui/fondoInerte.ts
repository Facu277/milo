/**
 * Pila de diálogos abiertos y fondo inerte.
 *
 * Mientras haya un {@code Modal} abierto, todos los hijos de {@code <body>} salvo la capa del
 * diálogo de más arriba reciben el atributo {@code inert}: el lector de pantalla no puede leer el
 * fondo en modo navegación y nada del fondo recibe foco ni clics. Con diálogos apilados, el de
 * abajo también queda inerte hasta que se cierre el de arriba.
 *
 * Solo se quita {@code inert} de los elementos que marcó esta pila (si algo ya era inerte antes
 * de abrir el diálogo, sigue así).
 */
const pila: HTMLElement[] = [];
const marcadosPorLaPila = new Set<Element>();

function actualizar(): void {
  const tope = pila[pila.length - 1];
  if (!tope) {
    marcadosPorLaPila.forEach((el) => el.removeAttribute('inert'));
    marcadosPorLaPila.clear();
    return;
  }
  for (const hijo of Array.from(document.body.children)) {
    if (hijo === tope) {
      if (marcadosPorLaPila.delete(hijo)) hijo.removeAttribute('inert');
      continue;
    }
    if (hijo.tagName === 'SCRIPT' || hijo.tagName === 'TEMPLATE') continue;
    if (!hijo.hasAttribute('inert')) {
      hijo.setAttribute('inert', '');
      marcadosPorLaPila.add(hijo);
    }
  }
  // Elementos que dejaron de estar en el body (p. ej. un diálogo ya desmontado).
  marcadosPorLaPila.forEach((el) => {
    if (el.parentElement !== document.body) marcadosPorLaPila.delete(el);
  });
}

/** Registra la capa de un diálogo abierto (hija directa de body) y vuelve inerte el resto. */
export function apilarDialogo(capa: HTMLElement): void {
  if (!pila.includes(capa)) pila.push(capa);
  actualizar();
}

/** Saca la capa de la pila (esté arriba o no) y restaura el fondo que corresponda. */
export function desapilarDialogo(capa: HTMLElement): void {
  const i = pila.indexOf(capa);
  if (i >= 0) pila.splice(i, 1);
  actualizar();
}

/** ¿Es el diálogo de más arriba? Solo ese atiende Escape y la trampa de foco. */
export function esDialogoSuperior(capa: HTMLElement | null): boolean {
  return capa !== null && pila[pila.length - 1] === capa;
}
