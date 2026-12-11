import { describe, expect, it } from 'vitest';
import { armarRectificacion } from './rectificacion';

const titular = { nombreCompleto: 'Juan Pérez', telefono: '+54 11 1111-1111', email: 'juan@example.com', dni: '30111222' };
const form = { ...titular, dni: titular.dni, passwordActual: '' };

describe('armarRectificacion', () => {
  it('envía solo los campos que cambiaron', () => {
    expect(armarRectificacion(titular, { ...form, telefono: '+54 11 2222-2222' })).toEqual({ telefono: '+54 11 2222-2222' });
  });

  it('exige passwordActual solo si cambia el email', () => {
    expect(armarRectificacion(titular, { ...form, email: 'NUEVO@example.com', passwordActual: 'secreta' })).toEqual({ email: 'nuevo@example.com', passwordActual: 'secreta' });
    expect(armarRectificacion(titular, { ...form, nombreCompleto: 'Juan I. Pérez', passwordActual: 'secreta' })).toEqual({ nombreCompleto: 'Juan I. Pérez' });
  });

  it('DNI vacío lo quita (se envía "") y uno nuevo se rectifica', () => {
    expect(armarRectificacion(titular, { ...form, dni: '' })).toEqual({ dni: '' });
    expect(armarRectificacion({ ...titular, dni: null }, { ...form, dni: '40123456' })).toEqual({ dni: '40123456' });
  });

  it('sin cambios devuelve un objeto vacío', () => {
    expect(armarRectificacion(titular, form)).toEqual({});
  });
});
