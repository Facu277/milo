import { describe, expect, it } from 'vitest';
import { esRutaDeAccionValida, estimarDesfaseMs, evaluarReprogramacion, faltanAlMenos48Hs, formatMinSeg, msRestantesBloqueo } from './reglas';

const MIN = 60_000;
const HORA = 60 * MIN;

describe('contador de 15:00 del checkout', () => {
  const creado = Date.parse('2026-12-11T10:00:00-03:00');
  const expira = '2026-12-11T10:15:00-03:00';

  it('arranca en 15:00 al crear la reserva', () => {
    expect(formatMinSeg(msRestantesBloqueo(expira, creado))).toBe('15:00');
  });

  it('se calcula desde bloqueoExpiraEn del servidor, no decrementando un timer', () => {
    expect(formatMinSeg(msRestantesBloqueo(expira, creado + 1000))).toBe('14:59');
    expect(formatMinSeg(msRestantesBloqueo(expira, creado + 14 * MIN + 30_000))).toBe('00:30');
  });

  it('llega a 00:00 y no queda negativo al vencer', () => {
    expect(msRestantesBloqueo(expira, creado + 15 * MIN)).toBe(0);
    expect(formatMinSeg(msRestantesBloqueo(expira, creado + 20 * MIN))).toBe('00:00');
  });

  it('corrige un reloj local adelantado con el desfase medido', () => {
    const relojLocalAdelantado = creado + 2 * MIN;
    const desfase = estimarDesfaseMs('2026-12-11T10:00:00-03:00', relojLocalAdelantado);
    expect(desfase).toBe(2 * MIN);
    expect(formatMinSeg(msRestantesBloqueo(expira, relojLocalAdelantado, desfase))).toBe('15:00');
  });

  it('nunca muestra más de 15:00 aunque el reloj local esté atrasado', () => {
    expect(formatMinSeg(msRestantesBloqueo(expira, creado - 10 * MIN))).toBe('15:00');
  });

  it('ignora desfases absurdos y fechas inválidas', () => {
    expect(estimarDesfaseMs('2026-12-11T10:00:00-03:00', creado + 5 * HORA)).toBe(0);
    expect(msRestantesBloqueo(null, creado)).toBe(0);
    expect(msRestantesBloqueo('no-es-fecha', creado)).toBe(0);
  });

  it('redondea hacia arriba para no mostrar 00:00 con tiempo restante', () => {
    expect(formatMinSeg(400)).toBe('00:01');
  });
});

describe('regla de 48 hs', () => {
  // Turno el lunes 14/12/2026 a las 11:00 (hora argentina).
  const fecha = '2026-12-14';
  const hora = '11:00:00';
  const inicio = Date.parse('2026-12-14T11:00:00-03:00');

  it('permite reprogramar con 48 hs exactas o más', () => {
    expect(faltanAlMenos48Hs(fecha, hora, inicio - 48 * HORA)).toBe(true);
    expect(faltanAlMenos48Hs(fecha, hora, inicio - 72 * HORA)).toBe(true);
  });

  it('bloquea la reprogramación a menos de 48 hs', () => {
    expect(faltanAlMenos48Hs(fecha, hora, inicio - 48 * HORA + 1000)).toBe(false);
    expect(faltanAlMenos48Hs(fecha, '11:00', inicio - 47 * HORA)).toBe(false);
  });

  const base = { estado: 'CONFIRMADO' as const, fecha, horaInicio: hora, reprogramable: true, esperandoDecisionCliente: false };

  it('combina el flag del backend con el reloj actual', () => {
    expect(evaluarReprogramacion(base, inicio - 50 * HORA)).toEqual({ habilitado: true, motivo: null });
    // La pantalla quedó abierta y el turno cruzó el límite: se apaga aunque el backend dijera true.
    expect(evaluarReprogramacion(base, inicio - 47 * HORA)).toEqual({ habilitado: false, motivo: 'menos-de-48hs' });
    expect(evaluarReprogramacion({ ...base, reprogramable: false }, inicio - 50 * HORA).habilitado).toBe(false);
  });

  it('no aplica las 48 hs tras una emergencia del prestador', () => {
    const emergencia = { ...base, esperandoDecisionCliente: true }; // sigue CONFIRMADO con canceladoPor
    expect(evaluarReprogramacion(emergencia, inicio - 2 * HORA)).toEqual({ habilitado: true, motivo: null });
  });

  it('no permite reprogramar turnos que no están confirmados', () => {
    expect(evaluarReprogramacion({ ...base, estado: 'EN_CURSO' }, inicio - 50 * HORA)).toEqual({ habilitado: false, motivo: 'estado' });
  });
});

describe('rutas de los botones de email', () => {
  const id = '60000000-0000-0000-0000-000000000104';
  it('acepta solo rutas internas de Mis turnos', () => {
    expect(esRutaDeAccionValida(`/mis-turnos/${id}`)).toBe(true);
    expect(esRutaDeAccionValida(`/mis-turnos/${id}/reprogramar`)).toBe(true);
    expect(esRutaDeAccionValida(`/mis-turnos/${id}/cancelar-con-reembolso`)).toBe(true);
    expect(esRutaDeAccionValida('https://evil.example/mis-turnos')).toBe(false);
    expect(esRutaDeAccionValida('//evil.example')).toBe(false);
    expect(esRutaDeAccionValida(`/admin/${id}`)).toBe(false);
  });
});
