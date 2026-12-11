import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { api } from '../../api/client';
import type { AgendaFranja, ServicioAsignado } from '../../api/types';
import { sessionStore } from '../../auth/session';
import { expectSinViolaciones } from '../../test/axe';
import { iniciarSesionComo, renderConProveedores, stubGet } from '../../test/utils';
import { EmpleadoDisponibilidadPage } from './EmpleadoDisponibilidadPage';

const SERVICIOS: ServicioAsignado[] = [{ servicioId: 's1', nombre: 'Limpieza facial profunda', duracionMinutos: 50, activo: true }];

const MARTES: AgendaFranja = {
  id: '50000000-0000-0000-0000-000000000002',
  empleadoId: 'usuario-empleado',
  empleadoNombre: 'Demo EMPLEADO',
  servicioId: null,
  servicioNombre: null,
  diaSemana: 2,
  horaInicio: '14:00:00',
  horaFin: '18:00:00',
  intervaloMinutos: 10,
  duracionPersonalizadaMinutos: null,
  duracionEfectivaMinutos: null,
};

/** La agenda devuelve la franja hasta que se borra (como el backend). */
function renderPagina() {
  iniciarSesionComo('EMPLEADO');
  let franjas = [MARTES];
  stubGet({ '/empleado/servicios': SERVICIOS, '/empleado/agenda': () => franjas });
  const del = vi.spyOn(api, 'delete').mockImplementation(async () => {
    franjas = [];
    return { data: undefined };
  });
  renderConProveedores(<EmpleadoDisponibilidadPage />);
  return { del };
}

describe('<EmpleadoDisponibilidadPage /> — eliminar franja', () => {
  afterEach(() => {
    vi.restoreAllMocks();
    sessionStore.cerrar();
  });

  it('pide confirmación; Escape cancela sin llamar al DELETE', async () => {
    const { del } = renderPagina();
    const icono = await screen.findByRole('button', { name: 'Eliminar franja de Martes 14:00' });
    await userEvent.click(icono);
    const dialogo = screen.getByRole('dialog', { name: 'Eliminar franja' });
    expect(dialogo).toHaveTextContent('Martes de 14:00 a 18:00 hs');
    await expectSinViolaciones();
    await userEvent.keyboard('{Escape}');
    expect(del).not.toHaveBeenCalled();
    expect(screen.getByText('14:00 a 18:00 hs')).toBeInTheDocument();
    expect(icono).toHaveFocus();
  });

  it('al confirmar borra la franja y, como el ícono ya no existe, el foco va al contenido principal', async () => {
    const { del } = renderPagina();
    await userEvent.click(await screen.findByRole('button', { name: 'Eliminar franja de Martes 14:00' }));
    await userEvent.click(within(screen.getByRole('dialog', { name: 'Eliminar franja' })).getByRole('button', { name: 'Eliminar franja' }));
    expect(del).toHaveBeenCalledWith(`/empleado/agenda/${MARTES.id}`);
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
    expect(await screen.findByText('No cargaste franjas todavía.')).toBeInTheDocument();
    expect(screen.getByRole('main')).toHaveFocus();
  });
});
