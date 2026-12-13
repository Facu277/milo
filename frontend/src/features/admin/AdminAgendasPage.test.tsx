import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { api } from '../../api/client';
import type { AgendaFranja, Empleado, NegocioConfiguracion } from '../../api/types';
import { sessionStore } from '../../auth/session';
import { expectSinViolaciones } from '../../test/axe';
import { errorApi, iniciarSesionComo, renderConProveedores, stubGet } from '../../test/utils';
import { AdminAgendasPage } from './AdminAgendasPage';

const SOFIA: Empleado = {
  id: '30000000-0000-0000-0000-000000000002',
  nombreCompleto: 'Sofía Méndez',
  email: 'sofia@esteticabelgrano.com.ar',
  telefono: null,
  rol: 'EMPLEADO',
  especializacion: 'Cosmetología',
  activo: true,
  servicios: [{ servicioId: 's1', nombre: 'Limpieza facial profunda', duracionMinutos: 50, activo: true }],
};

/** Franja genérica (todos los servicios) que además arrastra una duración personalizada vieja. */
const LUNES: AgendaFranja = {
  id: '50000000-0000-0000-0000-000000000001',
  empleadoId: SOFIA.id,
  empleadoNombre: SOFIA.nombreCompleto,
  servicioId: null,
  servicioNombre: null,
  diaSemana: 1,
  horaInicio: '09:00:00',
  horaFin: '13:00:00',
  intervaloMinutos: 10,
  duracionPersonalizadaMinutos: 40,
  duracionEfectivaMinutos: null,
};

function renderPagina({ flexible = false, franjas = [LUNES] }: { flexible?: boolean; franjas?: AgendaFranja[] } = {}) {
  iniciarSesionComo('ADMIN');
  const config: Partial<NegocioConfiguracion> = { id: 'negocio-1', duracionDefinidaPorAdmin: !flexible, estado: 'HABILITADO' };
  stubGet({
    '/admin/negocio': config,
    '/admin/empleados': flexible ? [{ ...SOFIA, servicios: [{ ...SOFIA.servicios[0]!, duracionMinutos: null }] }] : [SOFIA],
    '/admin/agendas': (c?: { params?: Record<string, unknown> }) =>
      c?.params?.empleadoId ? franjas.filter((f) => f.empleadoId === c.params?.empleadoId) : franjas,
  });
  return renderConProveedores(<AdminAgendasPage />);
}

async function abrirNuevaFranja() {
  const nueva = await screen.findByRole('button', { name: /nueva franja/i });
  expect(nueva).toBeDisabled();
  await screen.findByRole('option', { name: SOFIA.nombreCompleto });
  await userEvent.selectOptions(screen.getByLabelText(/prestador/i), SOFIA.id);
  await userEvent.click(nueva);
  return screen.getByRole('dialog', { name: `Nueva franja para ${SOFIA.nombreCompleto}` });
}

function setHora(dialogo: HTMLElement, etiqueta: RegExp, valor: string) {
  fireEvent.change(within(dialogo).getByLabelText(etiqueta), { target: { value: valor } });
}

async function escribir(campo: HTMLElement, valor: string) {
  await userEvent.clear(campo);
  if (valor) await userEvent.type(campo, valor);
}

describe('<AdminAgendasPage /> — franjas de agenda', () => {
  afterEach(() => {
    vi.restoreAllMocks();
    sessionStore.cerrar();
  });

  it('alta: con duración fija envía una franja genérica con el empleado como parámetro', async () => {
    renderPagina({ franjas: [] });
    const post = vi.spyOn(api, 'post').mockResolvedValue({ data: LUNES });
    const dialogo = await abrirNuevaFranja();
    await userEvent.selectOptions(within(dialogo).getByLabelText(/^día/i), '2');
    setHora(dialogo, /^desde/i, '10:00');
    setHora(dialogo, /^hasta/i, '14:30');
    await escribir(within(dialogo).getByLabelText(/intervalo/i), '15');
    await userEvent.click(within(dialogo).getByRole('button', { name: /guardar franja/i }));

    expect(post).toHaveBeenCalledWith(
      '/admin/agendas',
      { servicioId: null, diaSemana: 2, horaInicio: '10:00', horaFin: '14:30', intervaloMinutos: 15, duracionPersonalizadaMinutos: null },
      { params: { empleadoId: SOFIA.id } },
    );
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
  });

  it('regla dual (duración fija): la duración personalizada está deshabilitada y no se envía aunque la franja tenga una vieja', async () => {
    renderPagina();
    const put = vi.spyOn(api, 'put').mockResolvedValue({ data: LUNES });
    await userEvent.click(await screen.findByRole('button', { name: 'Editar franja de Lunes 09:00' }));
    const dialogo = screen.getByRole('dialog', { name: `Editar franja para ${SOFIA.nombreCompleto}` });

    expect(within(dialogo).getByLabelText(/^día/i)).toHaveValue('1');
    expect(within(dialogo).getByLabelText(/^desde/i)).toHaveValue('09:00');
    expect(within(dialogo).getByLabelText(/^hasta/i)).toHaveValue('13:00');
    expect(within(dialogo).getByLabelText(/intervalo/i)).toHaveValue(10);
    expect(within(dialogo).getByLabelText(/^servicio/i)).toHaveValue('');
    const duracion = within(dialogo).getByLabelText(/duración personalizada/i);
    expect(duracion).toBeDisabled();
    expect(duracion).toHaveAccessibleDescription(/se ignora: la duración la fija el admin/i);

    setHora(dialogo, /^hasta/i, '14:00');
    await userEvent.click(within(dialogo).getByRole('button', { name: /guardar franja/i }));
    expect(put).toHaveBeenCalledWith(`/admin/agendas/${LUNES.id}`, {
      servicioId: null,
      diaSemana: 1,
      horaInicio: '09:00',
      horaFin: '14:00',
      intervaloMinutos: 10,
      duracionPersonalizadaMinutos: null,
    });
  });

  it('validación: la hora de fin tiene que ser posterior a la de inicio', async () => {
    renderPagina({ franjas: [] });
    const post = vi.spyOn(api, 'post');
    const dialogo = await abrirNuevaFranja();
    setHora(dialogo, /^desde/i, '14:00');
    setHora(dialogo, /^hasta/i, '14:00');
    await userEvent.click(within(dialogo).getByRole('button', { name: /guardar franja/i }));

    const hasta = within(dialogo).getByLabelText(/^hasta/i);
    expect(hasta).toHaveAccessibleDescription('La hora de fin tiene que ser posterior a la de inicio.');
    expect(hasta).toHaveAttribute('aria-invalid', 'true');
    expect(hasta).toHaveFocus();
    expect(post).not.toHaveBeenCalled();
  });

  it('validación: horas obligatorias', async () => {
    renderPagina({ franjas: [] });
    const post = vi.spyOn(api, 'post');
    const dialogo = await abrirNuevaFranja();
    setHora(dialogo, /^desde/i, '');
    setHora(dialogo, /^hasta/i, '');
    await userEvent.click(within(dialogo).getByRole('button', { name: /guardar franja/i }));
    expect(within(dialogo).getByText('Indicá la hora de inicio.')).toBeInTheDocument();
    expect(within(dialogo).getByText('Indicá la hora de fin.')).toBeInTheDocument();
    expect(post).not.toHaveBeenCalled();
  });

  it.each([
    ['241', 'El intervalo entre turnos no puede superar los 240 minutos.'],
    ['-5', 'El intervalo entre turnos no puede ser negativo.'],
  ])('validación: intervalo de %s min → %s', async (intervalo, mensaje) => {
    renderPagina({ franjas: [] });
    const post = vi.spyOn(api, 'post');
    const dialogo = await abrirNuevaFranja();
    await escribir(within(dialogo).getByLabelText(/intervalo/i), intervalo);
    await userEvent.click(within(dialogo).getByRole('button', { name: /guardar franja/i }));
    expect(within(dialogo).getByLabelText(/intervalo/i)).toHaveAccessibleDescription(mensaje);
    expect(post).not.toHaveBeenCalled();
  });

  it('regla dual (duración flexible): servicio y duración personalizada son obligatorios', async () => {
    renderPagina({ flexible: true, franjas: [] });
    const post = vi.spyOn(api, 'post');
    const dialogo = await abrirNuevaFranja();
    expect(within(dialogo).getByText(/el negocio usa duración flexible/i)).toBeInTheDocument();
    expect(within(dialogo).getByLabelText(/^servicio/i)).toBeRequired();
    expect(within(dialogo).getByLabelText(/duración personalizada/i)).toBeEnabled();
    await userEvent.click(within(dialogo).getByRole('button', { name: /guardar franja/i }));

    expect(within(dialogo).getByLabelText(/^servicio/i)).toHaveAccessibleDescription('En modo flexible elegí el servicio de la franja.');
    expect(within(dialogo).getByLabelText(/duración personalizada/i)).toHaveAccessibleDescription(
      'En modo flexible indicá cuántos minutos te lleva el servicio.',
    );
    expect(within(dialogo).getByLabelText(/^servicio/i)).toHaveFocus();
    expect(post).not.toHaveBeenCalled();
  });

  it.each(['0', '721'])('regla dual (duración flexible): %s min está fuera de rango (1 a 720)', async (duracion) => {
    renderPagina({ flexible: true, franjas: [] });
    const post = vi.spyOn(api, 'post');
    const dialogo = await abrirNuevaFranja();
    await userEvent.selectOptions(within(dialogo).getByLabelText(/^servicio/i), 's1');
    await escribir(within(dialogo).getByLabelText(/duración personalizada/i), duracion);
    await userEvent.click(within(dialogo).getByRole('button', { name: /guardar franja/i }));
    expect(within(dialogo).getByText('La duración personalizada debe estar entre 1 y 720 minutos.')).toBeInTheDocument();
    expect(post).not.toHaveBeenCalled();
  });

  it('regla dual (duración flexible): envía el servicio y la duración personalizada del prestador', async () => {
    renderPagina({ flexible: true, franjas: [] });
    const post = vi.spyOn(api, 'post').mockResolvedValue({ data: LUNES });
    const dialogo = await abrirNuevaFranja();
    await userEvent.selectOptions(within(dialogo).getByLabelText(/^servicio/i), 's1');
    await escribir(within(dialogo).getByLabelText(/duración personalizada/i), '45');
    await userEvent.click(within(dialogo).getByRole('button', { name: /guardar franja/i }));
    expect(post).toHaveBeenCalledWith(
      '/admin/agendas',
      { servicioId: 's1', diaSemana: 1, horaInicio: '09:00', horaFin: '18:00', intervaloMinutos: 0, duracionPersonalizadaMinutos: 45 },
      { params: { empleadoId: SOFIA.id } },
    );
  });

  it('409 FRANJA_SOLAPADA: muestra el detail del backend y el modal sigue abierto', async () => {
    renderPagina();
    vi.spyOn(api, 'post').mockRejectedValue(
      errorApi(409, 'FRANJA_SOLAPADA', 'La franja se superpone con otra del mismo día y servicio (09:00 a 13:00).'),
    );
    const dialogo = await abrirNuevaFranja();
    setHora(dialogo, /^desde/i, '12:00');
    setHora(dialogo, /^hasta/i, '15:00');
    await userEvent.click(within(dialogo).getByRole('button', { name: /guardar franja/i }));
    const alerta = await within(dialogo).findByRole('alert');
    expect(alerta).toHaveTextContent('Conflicto con el estado actual');
    expect(alerta).toHaveTextContent('La franja se superpone con otra del mismo día y servicio (09:00 a 13:00).');
  });

  it('422 SERVICIO_NO_HABILITADO: muestra el detail del backend', async () => {
    renderPagina({ flexible: true, franjas: [] });
    vi.spyOn(api, 'post').mockRejectedValue(errorApi(422, 'SERVICIO_NO_HABILITADO', 'El empleado no está habilitado para prestar ese servicio.'));
    const dialogo = await abrirNuevaFranja();
    await userEvent.selectOptions(within(dialogo).getByLabelText(/^servicio/i), 's1');
    await escribir(within(dialogo).getByLabelText(/duración personalizada/i), '45');
    await userEvent.click(within(dialogo).getByRole('button', { name: /guardar franja/i }));
    expect(await within(dialogo).findByRole('alert')).toHaveTextContent('El empleado no está habilitado para prestar ese servicio.');
  });

  it('eliminar: pide confirmación; "Cancelar" no borra y devuelve el foco al ícono', async () => {
    renderPagina();
    const del = vi.spyOn(api, 'delete').mockResolvedValue({ data: undefined });
    const icono = await screen.findByRole('button', { name: 'Eliminar franja de Lunes 09:00' });
    await userEvent.click(icono);
    const dialogo = screen.getByRole('dialog', { name: 'Eliminar franja' });
    expect(dialogo).toHaveTextContent('Lunes de 09:00 a 13:00 hs');
    expect(dialogo).toHaveTextContent(SOFIA.nombreCompleto);
    // El foco inicial va a la opción segura.
    expect(within(dialogo).getByRole('button', { name: 'Cancelar' })).toHaveFocus();
    await expectSinViolaciones();
    await userEvent.click(within(dialogo).getByRole('button', { name: 'Cancelar' }));
    expect(del).not.toHaveBeenCalled();
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(icono).toHaveFocus();
  });

  it('eliminar: al confirmar llama al DELETE y cierra el diálogo', async () => {
    renderPagina();
    const del = vi.spyOn(api, 'delete').mockResolvedValue({ data: undefined });
    await userEvent.click(await screen.findByRole('button', { name: 'Eliminar franja de Lunes 09:00' }));
    await userEvent.click(within(screen.getByRole('dialog', { name: 'Eliminar franja' })).getByRole('button', { name: 'Eliminar franja' }));
    expect(del).toHaveBeenCalledWith(`/admin/agendas/${LUNES.id}`);
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
  });

  it('eliminar: si el backend rechaza, el error se muestra dentro del diálogo, que sigue abierto', async () => {
    renderPagina();
    vi.spyOn(api, 'delete').mockRejectedValue(errorApi(409, 'CONFLICTO', 'No se pudo eliminar la franja.'));
    await userEvent.click(await screen.findByRole('button', { name: 'Eliminar franja de Lunes 09:00' }));
    const dialogo = screen.getByRole('dialog', { name: 'Eliminar franja' });
    await userEvent.click(within(dialogo).getByRole('button', { name: 'Eliminar franja' }));
    expect(await within(dialogo).findByText('No se pudo eliminar la franja.')).toBeInTheDocument();
    expect(screen.getByRole('dialog', { name: 'Eliminar franja' })).toBeInTheDocument();
  });

  it('el formulario de franja no tiene violaciones de axe', async () => {
    renderPagina({ flexible: true });
    await abrirNuevaFranja();
    await expectSinViolaciones();
  });
});
