import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { Route, Routes } from 'react-router-dom';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { sessionStore } from '../../auth/session';
import { expectSinViolaciones } from '../../test/axe';
import { iniciarSesionComo, renderConProveedores } from '../../test/utils';
import { AppLayout } from './AppLayout';

function renderLayout(ruta: string) {
  return renderConProveedores(
    <Routes>
      <Route element={<AppLayout />}>
        <Route path="*" element={<h1>Contenido</h1>} />
      </Route>
    </Routes>,
    { ruta, sinMain: true },
  );
}

describe('<AppLayout /> — navegación por rol', () => {
  afterEach(() => sessionStore.cerrar());

  it('admin: barra lateral "Principal" con sus 9 destinos y menú desplegable que se cierra con Escape', async () => {
    iniciarSesionComo('ADMIN');
    renderLayout('/admin/agendas');
    const principal = screen.getByRole('navigation', { name: 'Principal' });
    expect(within(principal).getAllByRole('link')).toHaveLength(9);
    expect(within(principal).getByRole('link', { name: 'Agendas' })).toHaveAttribute('aria-current', 'page');

    const menu = screen.getByRole('button', { name: 'Menú' });
    expect(menu).toHaveAttribute('aria-expanded', 'false');
    expect(menu).toHaveAttribute('aria-controls', 'nav-principal');
    await userEvent.click(menu);
    expect(menu).toHaveAttribute('aria-expanded', 'true');
    within(principal).getByRole('link', { name: 'Clientes' }).focus();
    await userEvent.keyboard('{Escape}');
    expect(menu).toHaveAttribute('aria-expanded', 'false');
    expect(menu).toHaveFocus();
  });

  it('cliente: sin menú desplegable (sus 4 destinos entran en la barra inferior) y con "Salir" siempre visible', () => {
    iniciarSesionComo('CLIENTE');
    renderLayout('/mis-turnos');
    expect(screen.queryByRole('button', { name: 'Menú' })).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Salir' })).toBeInTheDocument();
    const inferior = screen.getByRole('navigation', { name: 'Accesos rápidos' });
    expect(within(inferior).getByRole('link', { name: 'Mis turnos' })).toHaveAttribute('aria-current', 'page');
  });

  it('portal sin sesión: Ingresar y Crear cuenta como acciones del header, no duplicadas en "Principal"', () => {
    renderLayout('/');
    const principal = screen.getByRole('navigation', { name: 'Principal' });
    expect(within(principal).queryByRole('link', { name: 'Ingresar' })).not.toBeInTheDocument();
    expect(within(principal).getByRole('link', { name: 'Reservar turno' })).toHaveAttribute('aria-current', 'page');
    expect(screen.getByRole('banner')).toContainElement(screen.getAllByRole('link', { name: 'Crear cuenta' })[0] ?? null);
  });

  it('landmarks únicos y sin violaciones de accesibilidad (owner)', async () => {
    iniciarSesionComo('OWNER');
    renderLayout('/owner');
    expect(screen.getByRole('banner')).toBeInTheDocument();
    expect(screen.getByRole('main')).toHaveAttribute('id', 'contenido');
    expect(screen.getByRole('contentinfo')).toBeInTheDocument();
    expect(screen.getAllByRole('navigation').map((n) => n.getAttribute('aria-label'))).toEqual(['Principal', 'Accesos rápidos']);
    await expectSinViolaciones();
  });
});

describe('<AppLayout /> — scroll al cambiar de vista', () => {
  afterEach(() => {
    sessionStore.cerrar();
    vi.restoreAllMocks();
  });

  it('al navegar a otra sección la página vuelve arriba (no conserva el eje Y de la vista anterior)', async () => {
    const scrollTo = vi.spyOn(window, 'scrollTo').mockImplementation(() => {});
    iniciarSesionComo('CLIENTE');
    renderLayout('/mis-turnos');
    scrollTo.mockClear();
    const principal = screen.getByRole('navigation', { name: 'Principal' });
    await userEvent.click(within(principal).getByRole('link', { name: 'Emails' }));
    expect(scrollTo).toHaveBeenCalledWith({ top: 0, left: 0, behavior: 'instant' });
  });
});
