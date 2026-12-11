import { render, screen, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { describe, expect, it } from 'vitest';
import { expectSinViolaciones } from '../../test/axe';
import { NAV } from './navegacion';
import { NavegacionInferior } from './NavegacionInferior';

function renderEn(ruta: string, items = NAV.CLIENTE) {
  return render(
    <MemoryRouter initialEntries={[ruta]}>
      <NavegacionInferior items={items} />
    </MemoryRouter>,
  );
}

describe('<NavegacionInferior />', () => {
  it('marca solo el destino actual con aria-current="page"', () => {
    renderEn('/mis-turnos');
    const nav = screen.getByRole('navigation', { name: 'Accesos rápidos' });
    expect(within(nav).getByRole('link', { name: 'Mis turnos' })).toHaveAttribute('aria-current', 'page');
    // "Reservar turno" apunta a "/" con `end`: no queda activo en otras rutas.
    expect(within(nav).getByRole('link', { name: 'Reservar' })).not.toHaveAttribute('aria-current');
    expect(within(nav).getByRole('link', { name: 'Emails' })).not.toHaveAttribute('aria-current');
  });

  it('en el inicio solo "Reservar" está activo', () => {
    renderEn('/');
    const actuales = screen.getAllByRole('link').filter((l) => l.getAttribute('aria-current') === 'page');
    expect(actuales).toHaveLength(1);
    expect(actuales[0]).toHaveAccessibleName('Reservar');
  });

  it('muestra como máximo 5 destinos con ícono + texto (admin tiene 9)', () => {
    renderEn('/admin/turnos', NAV.ADMIN);
    const links = within(screen.getByRole('navigation')).getAllByRole('link');
    expect(links).toHaveLength(5);
    expect(links.map((l) => l.textContent)).toEqual(['Métricas', 'Turnos', 'Servicios', 'Equipo', 'Agendas']);
    expect(screen.getByRole('link', { name: 'Turnos' })).toHaveAttribute('aria-current', 'page');
    // Los íconos son decorativos.
    links.forEach((l) => expect(l.querySelector('svg')?.closest('[aria-hidden]')).not.toBeNull());
  });

  it('usa el texto corto en la barra (p. ej. "Disponibilidad")', () => {
    renderEn('/empleado/disponibilidad', NAV.EMPLEADO);
    expect(screen.getByRole('link', { name: 'Disponibilidad' })).toHaveAttribute('aria-current', 'page');
    // "/empleado" lleva `end`: no se marca dentro de /empleado/disponibilidad.
    expect(screen.getByRole('link', { name: 'Mis turnos' })).not.toHaveAttribute('aria-current');
  });

  it('no tiene violaciones de accesibilidad', async () => {
    const { container } = renderEn('/bandeja');
    await expectSinViolaciones(container);
  });
});
