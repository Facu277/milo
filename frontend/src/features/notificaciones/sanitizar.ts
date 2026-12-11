import DOMPurify from 'dompurify';

/**
 * Sanitiza el HTML del email: solo perfil HTML (sin SVG/MathML), sin scripts, sin manejadores
 * on*, sin formularios ni iframes anidados. Exportado para testearlo.
 */
export function sanitizarHtmlEmail(html: string): string {
  return DOMPurify.sanitize(html, {
    USE_PROFILES: { html: true },
    FORBID_TAGS: ['form', 'input', 'button', 'iframe', 'object', 'embed', 'link', 'meta', 'base'],
    FORBID_ATTR: ['srcset'],
  });
}
