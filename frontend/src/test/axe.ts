import axe, { type AxeResults, type Result } from 'axe-core';
import { expect } from 'vitest';

/**
 * Auditoría automática de accesibilidad con axe-core (WCAG 2.0/2.1/2.2 A y AA + buenas
 * prácticas). Sustituye en CI a parte de la verificación manual con lector de pantalla.
 *
 * Limitación: jsdom no calcula estilos ni layout, así que axe NO puede evaluar el contraste de
 * color (regla {@code color-contrast}); se desactiva explícitamente y el contraste de la paleta
 * de Milo se verifica aparte (docs/07_accesibilidad_frontend.md). Tampoco se audita el interior
 * de los iframes con sandbox (cuerpo de los emails simulados).
 */
const OPCIONES: axe.RunOptions = {
  runOnly: { type: 'tag', values: ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa', 'wcag22aa', 'best-practice'] },
  rules: {
    'color-contrast': { enabled: false },
    'color-contrast-enhanced': { enabled: false },
  },
  resultTypes: ['violations'],
  // El cuerpo de los emails va en un <iframe sandbox=""> sin scripts: axe no puede inyectarse
  // ahí (y en jsdom tampoco). Igual se audita el <iframe> en sí (p. ej. frame-title).
  iframes: false,
};

function describir(v: Result): string {
  const nodos = v.nodes.map((n) => `    · ${n.target.join(' ')}\n      ${n.failureSummary?.replace(/\n/g, '\n      ') ?? ''}`).join('\n');
  return `[${v.impact ?? 'sin impacto'}] ${v.id}: ${v.help}\n${nodos}`;
}

export async function auditar(contenedor: Element = document.body): Promise<AxeResults> {
  return axe.run(contenedor, OPCIONES);
}

/** Falla con un detalle legible de cada violación encontrada. */
export async function expectSinViolaciones(contenedor: Element = document.body): Promise<void> {
  const resultado = await auditar(contenedor);
  const detalle = resultado.violations.map(describir).join('\n\n');
  expect(resultado.violations, `Violaciones de accesibilidad:\n${detalle}`).toHaveLength(0);
}
