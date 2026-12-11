import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { api } from '../../api/client';
import type { NegocioConfiguracion, Servicio } from '../../api/types';
import { sessionStore } from '../../auth/session';
import { expectSinViolaciones } from '../../test/axe';
import { errorApi, iniciarSesionComo, renderConProveedores, stubGet } from '../../test/utils';
import { AdminServiciosPage } from './AdminServiciosPage';

const CORTE: Servicio = {
  id: '40000000-0000-0000-0000-000000000001',
  nombre: 'Limpieza facial profunda',
  descripcion: 'Incluye extracción y máscara.',
  especializacion: 'Cosmetología',
  montoArs: '16500.00',
  duracionMinutos: 50,
  activo: true,
};

function config(duracionDefinidaPorAdmin: boolean): Partial<NegocioConfiguracion> {
  return { id: 'negocio-1', nombre: 'Estudio Estético Belgrano', duracionDefinidaPorAdmin, estado: 'HABILITADO' };
}

function renderPagina({ duracionFija = true, servicios = [CORTE] }: { duracionFija?: boolean; servicios?: Servicio[] } = {}) {
  iniciarSesionComo('ADMIN');
  stubGet({ '/admin/negocio': config(duracionFija), '/admin/servicios': servicios });
  return renderConProveedores(<AdminServiciosPage />);
}

async function abrirAlta() {
  await userEvent.click(await screen.findByRole('button', { name: /nuevo servicio/i }));
  return screen.getByRole('dialog', { name: 'Nuevo servicio' });
}

async function abrirEdicion() {
  await screen.findByText(CORTE.nombre);
  await userEvent.click(screen.getByRole('button', { name: /editar/i }));
  return screen.getByRole('dialog', { name: 'Editar servicio' });
}

describe('<AdminServiciosPage /> — ABM de servicios', () => {
  afterEach(() => {
    vi.restoreAllMocks();
    sessionStore.cerrar();
  });

  it('alta: envía el payload con el monto argentino convertido y cierra el modal', async () => {
    renderPagina();
    const post = vi.spyOn(api, 'post').mockResolvedValue({ data: { ...CORTE, id: 'nuevo' } });
    const dialogo = await abrirAlta();
    await userEvent.type(within(dialogo).getByLabelText(/^nombre/i), '  Peeling químico ');
    await userEvent.type(within(dialogo).getByLabelText(/especialización/i), 'Dermocosmética');
    await userEvent.type(within(dialogo).getByLabelText(/monto/i), '15.000,50');
    expect(within(dialogo).getByText(/se muestra como \$\s15\.000,50/i)).toBeInTheDocument();
    await userEvent.type(within(dialogo).getByLabelText(/duración/i), '45');
    await userEvent.click(within(dialogo).getByRole('button', { name: 'Guardar' }));

    expect(post).toHaveBeenCalledWith('/admin/servicios', {
      nombre: 'Peeling químico',
      descripcion: null,
      especializacion: 'Dermocosmética',
      montoArs: 15000.5,
      duracionMinutos: 45,
    });
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
  });

  it('"15.000" se interpreta como quince mil pesos (punto de miles), no como 15', async () => {
    renderPagina();
    const post = vi.spyOn(api, 'post').mockResolvedValue({ data: CORTE });
    const dialogo = await abrirAlta();
    await userEvent.type(within(dialogo).getByLabelText(/^nombre/i), 'Masaje');
    await userEvent.type(within(dialogo).getByLabelText(/monto/i), '15.000');
    await userEvent.type(within(dialogo).getByLabelText(/duración/i), '60');
    await userEvent.click(within(dialogo).getByRole('button', { name: 'Guardar' }));
    expect(post).toHaveBeenCalledWith('/admin/servicios', expect.objectContaining({ montoArs: 15000 }));
  });

  it('edición: precarga los datos y envía los cambios por PUT', async () => {
    renderPagina();
    const put = vi.spyOn(api, 'put').mockResolvedValue({ data: CORTE });
    const dialogo = await abrirEdicion();
    expect(within(dialogo).getByLabelText(/^nombre/i)).toHaveValue(CORTE.nombre);
    expect(within(dialogo).getByLabelText(/especialización/i)).toHaveValue('Cosmetología');
    expect(within(dialogo).getByLabelText(/descripción/i)).toHaveValue('Incluye extracción y máscara.');
    expect(within(dialogo).getByLabelText(/monto/i)).toHaveValue('16500,00');
    expect(within(dialogo).getByLabelText(/duración/i)).toHaveValue(50);

    const monto = within(dialogo).getByLabelText(/monto/i);
    await userEvent.clear(monto);
    await userEvent.type(monto, '18.200');
    const duracion = within(dialogo).getByLabelText(/duración/i);
    await userEvent.clear(duracion);
    await userEvent.type(duracion, '55');
    await userEvent.click(within(dialogo).getByRole('button', { name: 'Guardar' }));

    expect(put).toHaveBeenCalledWith(`/admin/servicios/${CORTE.id}`, {
      nombre: CORTE.nombre,
      descripcion: 'Incluye extracción y máscara.',
      especializacion: 'Cosmetología',
      montoArs: 18200,
      duracionMinutos: 55,
    });
  });

  it('validación: campos obligatorios vacíos no llegan al backend y el foco va al primer error', async () => {
    renderPagina();
    const post = vi.spyOn(api, 'post');
    const dialogo = await abrirAlta();
    await userEvent.click(within(dialogo).getByRole('button', { name: 'Guardar' }));

    expect(within(dialogo).getByText('El nombre del servicio es obligatorio.')).toBeInTheDocument();
    expect(within(dialogo).getByText('El monto en ARS es obligatorio.')).toBeInTheDocument();
    expect(within(dialogo).getByText(/la duración es obligatoria porque tu negocio define la duración/i)).toBeInTheDocument();
    const nombre = within(dialogo).getByLabelText(/^nombre/i);
    expect(nombre).toHaveAttribute('aria-invalid', 'true');
    expect(nombre).toHaveAccessibleDescription('El nombre del servicio es obligatorio.');
    expect(nombre).toHaveFocus();
    expect(post).not.toHaveBeenCalled();
  });

  it.each([
    ['0', 'El monto en ARS debe ser mayor a 0.'],
    ['-500', 'Ingresá un monto válido, por ejemplo 15.000 o 15.000,50.'],
    ['quince mil', 'Ingresá un monto válido, por ejemplo 15.000 o 15.000,50.'],
    ['15.000,505', 'El monto admite hasta 10 enteros y 2 decimales.'],
  ])('validación de monto ARS: "%s" → %s', async (monto, mensaje) => {
    renderPagina();
    const post = vi.spyOn(api, 'post');
    const dialogo = await abrirAlta();
    await userEvent.type(within(dialogo).getByLabelText(/^nombre/i), 'Masaje');
    await userEvent.type(within(dialogo).getByLabelText(/monto/i), monto);
    await userEvent.type(within(dialogo).getByLabelText(/duración/i), '60');
    await userEvent.click(within(dialogo).getByRole('button', { name: 'Guardar' }));
    expect(within(dialogo).getByText(mensaje)).toBeInTheDocument();
    expect(within(dialogo).getByLabelText(/monto/i)).toHaveFocus();
    expect(post).not.toHaveBeenCalled();
  });

  it.each([
    ['0', 'La duración debe ser mayor a 0 minutos.'],
    ['721', 'La duración no puede superar los 720 minutos.'],
    ['30.5', 'La duración tiene que ser un número entero de minutos.'],
  ])('validación de duración: %s min → %s', async (duracion, mensaje) => {
    renderPagina();
    const post = vi.spyOn(api, 'post');
    const dialogo = await abrirAlta();
    await userEvent.type(within(dialogo).getByLabelText(/^nombre/i), 'Masaje');
    await userEvent.type(within(dialogo).getByLabelText(/monto/i), '9000');
    await userEvent.type(within(dialogo).getByLabelText(/duración/i), duracion);
    await userEvent.click(within(dialogo).getByRole('button', { name: 'Guardar' }));
    expect(within(dialogo).getByText(mensaje)).toBeInTheDocument();
    expect(post).not.toHaveBeenCalled();
  });

  it('regla dual: con duración flexible la duración del servicio es opcional y viaja como null', async () => {
    renderPagina({ duracionFija: false });
    const post = vi.spyOn(api, 'post').mockResolvedValue({ data: CORTE });
    expect(await screen.findByText(/duración flexible: la define cada empleado en su agenda/i)).toBeInTheDocument();
    const dialogo = await abrirAlta();
    const duracion = within(dialogo).getByLabelText(/duración/i);
    expect(duracion).not.toBeRequired();
    expect(within(dialogo).getByText(/opcional: la duración la define cada empleado/i)).toBeInTheDocument();
    await userEvent.type(within(dialogo).getByLabelText(/^nombre/i), 'Masaje descontracturante');
    await userEvent.type(within(dialogo).getByLabelText(/monto/i), '12000');
    await userEvent.click(within(dialogo).getByRole('button', { name: 'Guardar' }));
    expect(post).toHaveBeenCalledWith('/admin/servicios', expect.objectContaining({ duracionMinutos: null, montoArs: 12000 }));
  });

  it('regla dual: con duración fija por el admin la duración es obligatoria', async () => {
    renderPagina({ duracionFija: true });
    expect(await screen.findByText(/la duración de cada servicio la definís vos/i)).toBeInTheDocument();
    const dialogo = await abrirAlta();
    expect(within(dialogo).getByLabelText(/duración/i)).toBeRequired();
  });

  it('muestra el detail del backend cuando la regla de negocio falla (400 DURACION_REQUERIDA)', async () => {
    renderPagina();
    vi.spyOn(api, 'post').mockRejectedValue(
      errorApi(400, 'DURACION_REQUERIDA', 'La duración del servicio es obligatoria porque el negocio define la duración por servicio.'),
    );
    const dialogo = await abrirAlta();
    await userEvent.type(within(dialogo).getByLabelText(/^nombre/i), 'Masaje');
    await userEvent.type(within(dialogo).getByLabelText(/monto/i), '9000');
    await userEvent.type(within(dialogo).getByLabelText(/duración/i), '30');
    await userEvent.click(within(dialogo).getByRole('button', { name: 'Guardar' }));
    expect(await within(dialogo).findByRole('alert')).toHaveTextContent(
      'La duración del servicio es obligatoria porque el negocio define la duración por servicio.',
    );
    // El modal sigue abierto para corregir.
    expect(screen.getByRole('dialog', { name: 'Nuevo servicio' })).toBeInTheDocument();
  });

  it('muestra los errores por campo de un 400 VALIDACION junto al campo', async () => {
    renderPagina();
    vi.spyOn(api, 'put').mockRejectedValue(
      errorApi(400, 'VALIDACION', 'El nombre no puede superar los 150 caracteres.', [
        { campo: 'nombre', mensaje: 'El nombre no puede superar los 150 caracteres.' },
      ]),
    );
    const dialogo = await abrirEdicion();
    await userEvent.click(within(dialogo).getByRole('button', { name: 'Guardar' }));
    const nombre = within(dialogo).getByLabelText(/^nombre/i);
    await waitFor(() => expect(nombre).toHaveAccessibleDescription('El nombre no puede superar los 150 caracteres.'));
    expect(nombre).toHaveAttribute('aria-invalid', 'true');
  });

  it('baja: pide confirmación y solo llama al DELETE al confirmar', async () => {
    renderPagina();
    const del = vi.spyOn(api, 'delete').mockResolvedValue({ data: undefined });
    await screen.findByText(CORTE.nombre);

    await userEvent.click(screen.getByRole('button', { name: /baja/i }));
    let dialogo = screen.getByRole('dialog', { name: 'Dar de baja el servicio' });
    expect(dialogo).toHaveTextContent(`“${CORTE.nombre}” deja de ofrecerse en el portal`);
    await userEvent.click(within(dialogo).getByRole('button', { name: 'Cancelar' }));
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(del).not.toHaveBeenCalled();

    await userEvent.click(screen.getByRole('button', { name: /baja/i }));
    dialogo = screen.getByRole('dialog', { name: 'Dar de baja el servicio' });
    await userEvent.click(within(dialogo).getByRole('button', { name: 'Dar de baja' }));
    expect(del).toHaveBeenCalledWith(`/admin/servicios/${CORTE.id}`);
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
  });

  it('desactivar: pide confirmación (como la baja) y recién al confirmar envía PATCH /estado', async () => {
    renderPagina();
    const patch = vi.spyOn(api, 'patch').mockResolvedValue({ data: { ...CORTE, activo: false } });
    await screen.findByText(CORTE.nombre);
    const disparador = screen.getByRole('button', { name: /desactivar/i });
    await userEvent.click(disparador);
    const dialogo = screen.getByRole('dialog', { name: 'Desactivar el servicio' });
    expect(dialogo).toHaveTextContent(CORTE.nombre);
    expect(within(dialogo).getByRole('button', { name: 'Cancelar' })).toHaveFocus();
    await userEvent.click(within(dialogo).getByRole('button', { name: 'Cancelar' }));
    expect(patch).not.toHaveBeenCalled();
    expect(disparador).toHaveFocus();

    await userEvent.click(disparador);
    await userEvent.click(within(screen.getByRole('dialog', { name: 'Desactivar el servicio' })).getByRole('button', { name: 'Desactivar' }));
    expect(patch).toHaveBeenCalledWith(`/admin/servicios/${CORTE.id}/estado`, { activo: false });
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
  });

  it('activar un servicio inactivo no pide confirmación', async () => {
    renderPagina({ servicios: [{ ...CORTE, activo: false }] });
    const patch = vi.spyOn(api, 'patch').mockResolvedValue({ data: CORTE });
    await screen.findByText(CORTE.nombre);
    await userEvent.click(screen.getByRole('button', { name: /^activar/i }));
    expect(patch).toHaveBeenCalledWith(`/admin/servicios/${CORTE.id}/estado`, { activo: true });
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  });

  it('el modal de alta no tiene violaciones de axe y Escape lo cierra devolviendo el foco', async () => {
    renderPagina();
    const disparador = await screen.findByRole('button', { name: /nuevo servicio/i });
    await userEvent.click(disparador);
    expect(screen.getByLabelText(/^nombre/i)).toHaveFocus();
    await expectSinViolaciones();
    await userEvent.keyboard('{Escape}');
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(disparador).toHaveFocus();
  });
});
