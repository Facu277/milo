import { describe, expect, it } from 'vitest';
import { hayErrores, validarEmpleado, validarFranja, validarServicio } from './validacion';

describe('validarServicio', () => {
  const valido = { nombre: 'Corte', montoArs: '15.000', duracionMinutos: '45' };

  it('acepta un servicio válido', () => {
    expect(hayErrores(validarServicio(valido, true))).toBe(false);
  });

  it('regla dual: la duración es obligatoria solo si la define el admin', () => {
    expect(validarServicio({ ...valido, duracionMinutos: '' }, true).duracionMinutos).toMatch(/obligatoria/);
    expect(validarServicio({ ...valido, duracionMinutos: '' }, false).duracionMinutos).toBeUndefined();
  });

  it('el borde de 720 minutos es válido y 721 no', () => {
    expect(validarServicio({ ...valido, duracionMinutos: '720' }, true).duracionMinutos).toBeUndefined();
    expect(validarServicio({ ...valido, duracionMinutos: '721' }, true).duracionMinutos).toMatch(/720/);
  });

  it('monto: 0,01 es válido; más de 10 enteros no', () => {
    expect(validarServicio({ ...valido, montoArs: '0,01' }, true).montoArs).toBeUndefined();
    expect(validarServicio({ ...valido, montoArs: '12345678901' }, true).montoArs).toMatch(/10 enteros/);
  });
});

describe('validarEmpleado', () => {
  it('en la edición no exige email ni contraseña', () => {
    expect(validarEmpleado({ nombreCompleto: 'Ana', email: '', telefono: '', password: '' }, false)).toEqual({});
  });

  it('contraseña: 8 y 72 caracteres son los bordes válidos', () => {
    const base = { nombreCompleto: 'Ana', email: 'ana@example.com', telefono: '' };
    expect(validarEmpleado({ ...base, password: 'x'.repeat(8) }, true).password).toBeUndefined();
    expect(validarEmpleado({ ...base, password: 'x'.repeat(72) }, true).password).toBeUndefined();
    expect(validarEmpleado({ ...base, password: 'x'.repeat(73) }, true).password).toMatch(/entre 8 y 72/);
  });
});

describe('validarFranja', () => {
  const base = { servicioId: '', horaInicio: '09:00', horaFin: '18:00', intervaloMinutos: '0', duracionPersonalizadaMinutos: '' };

  it('con duración fija una franja genérica es válida', () => {
    expect(validarFranja(base, false)).toEqual({});
  });

  it('intervalo: 240 es el máximo', () => {
    expect(validarFranja({ ...base, intervaloMinutos: '240' }, false).intervaloMinutos).toBeUndefined();
    expect(validarFranja({ ...base, intervaloMinutos: '241' }, false).intervaloMinutos).toMatch(/240/);
  });

  it('fin anterior al inicio es inválido', () => {
    expect(validarFranja({ ...base, horaInicio: '18:00', horaFin: '09:00' }, false).horaFin).toMatch(/posterior/);
  });
});
