import { describe, expect, it } from 'vitest';
import { sanitizarHtmlEmail } from './sanitizar';

describe('sanitizarHtmlEmail', () => {
  it('elimina scripts, manejadores de eventos y URLs javascript:', () => {
    const limpio = sanitizarHtmlEmail('<p onclick="robar()">Hola</p><script>alert(1)</script><img src=x onerror="alert(2)"><a href="javascript:alert(3)">x</a>');
    expect(limpio).not.toMatch(/script|onclick|onerror|javascript:/i);
    expect(limpio).toContain('<p>Hola</p>');
  });

  it('quita formularios e iframes y conserva el formato del email', () => {
    const limpio = sanitizarHtmlEmail('<h2 style="color:red">Turno</h2><form><input name="p"></form><iframe src="https://x"></iframe><strong>ok</strong>');
    expect(limpio).not.toMatch(/<form|<input|<iframe/i);
    expect(limpio).toContain('<h2 style="color:red">Turno</h2>');
    expect(limpio).toContain('<strong>ok</strong>');
  });
});
