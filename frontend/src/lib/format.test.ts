import { describe, expect, it } from 'vitest';
import { capitalizar, formatARS, formatFechaCorta, formatFechaLarga, formatHora, hoyArgentina, montoParaTransferir, parsearMontoArs, sumarDias } from './format';

/** Intl separa "$" del número con un espacio no separable (U+00A0); se normaliza para comparar. */
const normalizar = (s: string) => s.replace(/\u00a0/g, ' ');

describe('formatARS', () => {
  it('formatea pesos argentinos como "$ 15.000,00"', () => {
    expect(normalizar(formatARS(15000))).toBe('$ 15.000,00');
  });

  it('acepta el BigDecimal del backend como número o como texto', () => {
    expect(normalizar(formatARS(28500.0))).toBe('$ 28.500,00');
    expect(normalizar(formatARS('16500.00'))).toBe('$ 16.500,00');
    expect(normalizar(formatARS(1234567.5))).toBe('$ 1.234.567,50');
  });

  it('usa un espacio no separable para que "$" y el monto no se corten', () => {
    expect(formatARS(100)).toContain('\u00a0');
  });

  it('devuelve un guion para valores ausentes o inválidos', () => {
    expect(formatARS(null)).toBe('—');
    expect(formatARS(undefined)).toBe('—');
    expect(formatARS('abc')).toBe('—');
  });
});

describe('montoParaTransferir', () => {
  it('deja el importe listo para pegar en una app bancaria (sin "$" ni miles, coma decimal)', () => {
    expect(montoParaTransferir(15000)).toBe('15000,00');
    expect(montoParaTransferir('16500.5')).toBe('16500,50');
  });

  it('devuelve cadena vacía para valores ausentes o inválidos', () => {
    expect(montoParaTransferir(null)).toBe('');
    expect(montoParaTransferir('abc')).toBe('');
  });
});

describe('fechas y horas', () => {
  it('recorta la hora del backend a HH:mm', () => {
    expect(formatHora('11:00:00')).toBe('11:00');
  });

  it('formatea la fecha en es-AR sin correrse de día', () => {
    expect(formatFechaLarga('2026-12-14')).toBe('lunes, 14 de diciembre de 2026');
  });

  it('capitaliza solo la primera letra (no "De Diciembre De")', () => {
    expect(capitalizar(formatFechaLarga('2026-12-14'))).toBe('Lunes, 14 de diciembre de 2026');
    expect(formatFechaCorta('2026-12-14')).toMatch(/^Lun\.? 14/);
  });

  it('calcula "hoy" en la zona horaria de Argentina', () => {
    // 02:30 UTC del 15/12 son las 23:30 del 14/12 en Buenos Aires (UTC-3).
    expect(hoyArgentina(new Date('2026-12-15T02:30:00Z'))).toBe('2026-12-14');
  });

  it('suma días de calendario cruzando meses y años', () => {
    expect(sumarDias('2026-12-30', 3)).toBe('2027-01-02');
    expect(sumarDias('2026-03-01', -1)).toBe('2026-02-28');
  });
});

describe('parsearMontoArs', () => {
  it.each([
    ['15000', 15000],
    ['15.000', 15000],
    ['1.234.567', 1234567],
    ['15.000,50', 15000.5],
    ['15000,5', 15000.5],
    ['$ 15.000,00', 15000],
    ['15000.50', 15000.5],
    ['1.5', 1.5],
  ])('"%s" → %d', (texto, esperado) => {
    expect(parsearMontoArs(texto)).toBe(esperado);
  });

  it.each(['', '   ', 'quince', '15,000,00', '1.50.0', '-500', '15.00,5'])('"%s" no es un monto válido', (texto) => {
    expect(parsearMontoArs(texto)).toBeNull();
  });
});
