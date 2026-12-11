import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { api } from '../../api/client';
import type { Empleado, Servicio } from '../../api/types';
import { sessionStore } from '../../auth/session';
import { expectSinViolaciones } from '../../test/axe';
import { errorApi, iniciarSesionComo, renderConProveedores, stubGet } from '../../test/utils';
import { AdminEmpleadosPage } from './AdminEmpleadosPage';

const ADMIN_ID = '30000000-0000-0000-0000-000000000001';

const LUCIA: Empleado = {
  id: ADMIN_ID,
  nombreCompleto: 'Lucía Fernández',
  email: 'lucia@esteticabelgrano.com.ar',
  telefono: '+54 11 4783-2200',
  rol: 'ADMIN',
  especializacion: null,
  activo: true,
  servicios: [],
};

const SOFIA: Empleado = {
  id: '30000000-0000-0000-0000-000000000002',
  nombreCompleto: 'Sofía Méndez',
  email: 'sofia@esteticabelgrano.com.ar',
  telefono: '+54 11 5555-0101',
  rol: 'EMPLEADO',
  especializacion: 'Cosmetología',
  activo: true,
  servicios: [{ servicioId: 's1', nombre: 'Limpieza facial profunda', duracionMinutos: 50, activo: true }],
};

const SERVICIOS: Servicio[] = [
  { id: 's1', nombre: 'Limpieza facial profunda', descripcion: null, especializacion: null, montoArs: 16500, duracionMinutos: 50, activo: true },
  { id: 's2', nombre: 'Peeling químico', descripcion: null, especializacion: null, montoArs: 22000, duracionMinutos: 40, activo: true },
];

function renderPagina() {
  iniciarSesionComo('ADMIN', { id: ADMIN_ID, nombre: LUCIA.nombreCompleto });
  stubGet({ '/admin/empleados': [LUCIA, SOFIA], '/admin/servicios': SERVICIOS });
  return renderConProveedores(<AdminEmpleadosPage />);
}

async function abrirAlta() {
  await userEvent.click(await screen.findByRole('button', { name: /sumar integrante/i }));
  return screen.getByRole('dialog', { name: 'Sumar integrante' });
}

async function tarjetaDe(nombre: string) {
  return (await screen.findByText(nombre)).closest('li') as HTMLElement;
}

describe('<AdminEmpleadosPage /> — ABM del equipo', () => {
  afterEach(() => {
    vi.restoreAllMocks();
    sessionStore.cerrar();
  });

  it('alta: envía nombre, email, contraseña, rol y datos opcionales normalizados', async () => {
    renderPagina();
    const post = vi.spyOn(api, 'post').mockResolvedValue({ data: SOFIA });
    const dialogo = await abrirAlta();
    await userEvent.type(within(dialogo).getByLabelText(/nombre completo/i), ' Camila Rojas ');
    await userEvent.type(within(dialogo).getByLabelText(/email de acceso/i), 'camila@esteticabelgrano.com.ar');
    await userEvent.type(within(dialogo).getByLabelText(/contraseña inicial/i), 'Empleado123!');
    await userEvent.selectOptions(within(dialogo).getByLabelText(/^rol/i), 'ADMIN');
    await userEvent.type(within(dialogo).getByLabelText(/especialización/i), 'Masajes');
    await userEvent.click(within(dialogo).getByRole('button', { name: 'Guardar' }));

    expect(post).toHaveBeenCalledWith('/admin/empleados', {
      nombreCompleto: 'Camila Rojas',
      email: 'camila@esteticabelgrano.com.ar',
      password: 'Empleado123!',
      telefono: null,
      rol: 'ADMIN',
      especializacion: 'Masajes',
    });
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
  });

  it('edición: precarga los datos, oculta email/contraseña y envía los cambios por PUT', async () => {
    renderPagina();
    const put = vi.spyOn(api, 'put').mockResolvedValue({ data: SOFIA });
    await userEvent.click(within(await tarjetaDe(SOFIA.nombreCompleto)).getByRole('button', { name: /editar/i }));
    const dialogo = screen.getByRole('dialog', { name: 'Editar integrante' });

    expect(within(dialogo).getByLabelText(/nombre completo/i)).toHaveValue('Sofía Méndez');
    expect(within(dialogo).getByLabelText(/teléfono/i)).toHaveValue('+54 11 5555-0101');
    expect(within(dialogo).getByLabelText(/^rol/i)).toHaveValue('EMPLEADO');
    expect(within(dialogo).getByLabelText(/especialización/i)).toHaveValue('Cosmetología');
    expect(within(dialogo).queryByLabelText(/email de acceso/i)).not.toBeInTheDocument();
    expect(within(dialogo).queryByLabelText(/contraseña/i)).not.toBeInTheDocument();

    const telefono = within(dialogo).getByLabelText(/teléfono/i);
    await userEvent.clear(telefono);
    await userEvent.type(telefono, '+54 11 6000-1234');
    await userEvent.clear(within(dialogo).getByLabelText(/especialización/i));
    await userEvent.click(within(dialogo).getByRole('button', { name: 'Guardar' }));

    expect(put).toHaveBeenCalledWith(`/admin/empleados/${SOFIA.id}`, {
      nombreCompleto: 'Sofía Méndez',
      telefono: '+54 11 6000-1234',
      rol: 'EMPLEADO',
      especializacion: null,
    });
  });

  it('validación: nombre, email y contraseña obligatorios en el alta', async () => {
    renderPagina();
    const post = vi.spyOn(api, 'post');
    const dialogo = await abrirAlta();
    await userEvent.click(within(dialogo).getByRole('button', { name: 'Guardar' }));

    expect(within(dialogo).getByText('El nombre completo es obligatorio.')).toBeInTheDocument();
    expect(within(dialogo).getByText('El email es obligatorio.')).toBeInTheDocument();
    expect(within(dialogo).getByText('La contraseña es obligatoria.')).toBeInTheDocument();
    expect(within(dialogo).getByLabelText(/nombre completo/i)).toHaveFocus();
    expect(post).not.toHaveBeenCalled();
  });

  it('validación: formato de email, largo de contraseña (8 a 72) y teléfono', async () => {
    renderPagina();
    const post = vi.spyOn(api, 'post');
    const dialogo = await abrirAlta();
    await userEvent.type(within(dialogo).getByLabelText(/nombre completo/i), 'Camila Rojas');
    await userEvent.type(within(dialogo).getByLabelText(/email de acceso/i), 'camila@sin-dominio');
    await userEvent.type(within(dialogo).getByLabelText(/contraseña inicial/i), 'corta');
    await userEvent.type(within(dialogo).getByLabelText(/teléfono/i), 'llamar a la tarde');
    await userEvent.click(within(dialogo).getByRole('button', { name: 'Guardar' }));

    expect(within(dialogo).getByLabelText(/email de acceso/i)).toHaveAccessibleDescription('El email no tiene un formato válido.');
    expect(within(dialogo).getByLabelText(/contraseña inicial/i)).toHaveAccessibleDescription('La contraseña debe tener entre 8 y 72 caracteres.');
    expect(within(dialogo).getByLabelText(/teléfono/i)).toHaveAccessibleDescription(/el teléfono solo admite dígitos/i);
    expect(within(dialogo).getByLabelText(/email de acceso/i)).toHaveFocus();
    expect(post).not.toHaveBeenCalled();
  });

  it('409 EMAIL_YA_REGISTRADO: muestra el mensaje del backend y deja el modal abierto', async () => {
    renderPagina();
    vi.spyOn(api, 'post').mockRejectedValue(errorApi(409, 'EMAIL_YA_REGISTRADO', 'Ya existe una cuenta registrada con ese email.'));
    const dialogo = await abrirAlta();
    await userEvent.type(within(dialogo).getByLabelText(/nombre completo/i), 'Camila Rojas');
    await userEvent.type(within(dialogo).getByLabelText(/email de acceso/i), 'sofia@esteticabelgrano.com.ar');
    await userEvent.type(within(dialogo).getByLabelText(/contraseña inicial/i), 'Empleado123!');
    await userEvent.click(within(dialogo).getByRole('button', { name: 'Guardar' }));

    expect(await within(dialogo).findByRole('alert')).toHaveTextContent('Ya existe una cuenta registrada con ese email.');
    expect(screen.getByRole('dialog', { name: 'Sumar integrante' })).toBeInTheDocument();
  });

  it('422 ULTIMO_ADMIN_ACTIVO al quitarse el rol de admin: muestra el detail', async () => {
    renderPagina();
    vi.spyOn(api, 'put').mockRejectedValue(errorApi(422, 'ULTIMO_ADMIN_ACTIVO', 'El negocio debe conservar al menos un administrador activo.'));
    await userEvent.click(within(await tarjetaDe(LUCIA.nombreCompleto)).getByRole('button', { name: /editar/i }));
    const dialogo = screen.getByRole('dialog', { name: 'Editar integrante' });
    await userEvent.selectOptions(within(dialogo).getByLabelText(/^rol/i), 'EMPLEADO');
    await userEvent.click(within(dialogo).getByRole('button', { name: 'Guardar' }));
    expect(await within(dialogo).findByRole('alert')).toHaveTextContent('El negocio debe conservar al menos un administrador activo.');
  });

  it('desactivar: pide confirmación antes del PATCH /estado; el admin no puede desactivarse a sí mismo', async () => {
    renderPagina();
    const patch = vi.spyOn(api, 'patch').mockResolvedValue({ data: { ...SOFIA, activo: false } });
    expect(within(await tarjetaDe(LUCIA.nombreCompleto)).queryByRole('button', { name: /desactivar/i })).not.toBeInTheDocument();
    const disparador = within(await tarjetaDe(SOFIA.nombreCompleto)).getByRole('button', { name: /desactivar/i });

    await userEvent.click(disparador);
    let dialogo = screen.getByRole('dialog', { name: 'Desactivar integrante' });
    expect(dialogo).toHaveTextContent(SOFIA.nombreCompleto);
    await expectSinViolaciones();
    await userEvent.keyboard('{Escape}');
    expect(patch).not.toHaveBeenCalled();
    expect(disparador).toHaveFocus();

    await userEvent.click(disparador);
    dialogo = screen.getByRole('dialog', { name: 'Desactivar integrante' });
    await userEvent.click(within(dialogo).getByRole('button', { name: 'Desactivar' }));
    expect(patch).toHaveBeenCalledWith(`/admin/empleados/${SOFIA.id}/estado`, { activo: false });
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
  });

  it('activar un integrante inactivo no pide confirmación', async () => {
    stubGet({ '/admin/empleados': [LUCIA, { ...SOFIA, activo: false }], '/admin/servicios': SERVICIOS });
    iniciarSesionComo('ADMIN', { id: ADMIN_ID });
    renderConProveedores(<AdminEmpleadosPage />);
    const patch = vi.spyOn(api, 'patch').mockResolvedValue({ data: SOFIA });
    await userEvent.click(within(await tarjetaDe(SOFIA.nombreCompleto)).getByRole('button', { name: /^activar/i }));
    expect(patch).toHaveBeenCalledWith(`/admin/empleados/${SOFIA.id}/estado`, { activo: true });
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  });

  it('habilitación de servicios: marcar y desmarcar llama a PUT/DELETE del par empleado-servicio', async () => {
    renderPagina();
    const put = vi.spyOn(api, 'put').mockResolvedValue({ data: [] });
    const del = vi.spyOn(api, 'delete').mockResolvedValue({ data: [] });
    await userEvent.click(within(await tarjetaDe(SOFIA.nombreCompleto)).getByRole('button', { name: /servicios/i }));
    const dialogo = screen.getByRole('dialog', { name: `Servicios de ${SOFIA.nombreCompleto}` });
    const limpieza = await within(dialogo).findByRole('checkbox', { name: /limpieza facial/i });
    expect(limpieza).toBeChecked();
    await userEvent.click(within(dialogo).getByRole('checkbox', { name: /peeling/i }));
    expect(put).toHaveBeenCalledWith(`/admin/empleados/${SOFIA.id}/servicios/s2`);
    await waitFor(() => expect(limpieza).toBeEnabled());
    await userEvent.click(limpieza);
    expect(del).toHaveBeenCalledWith(`/admin/empleados/${SOFIA.id}/servicios/s1`);
  });

  it('el modal de alta no tiene violaciones de axe y Tab no se escapa del diálogo', async () => {
    renderPagina();
    const dialogo = await abrirAlta();
    await expectSinViolaciones();
    const cerrar = within(dialogo).getByRole('button', { name: 'Cerrar' });
    const guardar = within(dialogo).getByRole('button', { name: 'Guardar' });
    guardar.focus();
    await userEvent.tab();
    expect(cerrar).toHaveFocus();
    await userEvent.tab({ shift: true });
    expect(guardar).toHaveFocus();
  });
});
