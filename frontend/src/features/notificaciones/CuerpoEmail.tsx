import { useMemo } from 'react';
import { sanitizarHtmlEmail } from './sanitizar';

/**
 * Cuerpo del email simulado. Doble barrera: HTML sanitizado con DOMPurify y renderizado en un
 * iframe con {@code sandbox=""} (sin scripts, sin mismo origen, sin navegación). Los botones
 * de acción del email se muestran aparte, como botones reales de la app.
 */
export function CuerpoEmail({ html, titulo }: { html: string; titulo: string }) {
  const documento = useMemo(
    () =>
      `<!doctype html><html lang="es-AR"><head><meta charset="utf-8"><style>body{font-family:system-ui,-apple-system,'Segoe UI',Roboto,sans-serif;margin:16px;line-height:1.5}a{pointer-events:none}</style></head><body>${sanitizarHtmlEmail(html)}</body></html>`,
    [html],
  );
  return <iframe title={`Contenido del email: ${titulo}`} sandbox="" srcDoc={documento} className="h-[28rem] w-full rounded-control border border-borde bg-white" />;
}
