import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { expectSinViolaciones } from '../../test/axe';
import { PageHeader } from './Card';

describe('<PageHeader />', () => {
  it('renderiza un único H1 con la instrucción de la página', () => {
    render(<PageHeader titulo="Mis turnos" descripcion="Acá ves tus turnos. Tocá uno para ver el detalle." />);
    expect(screen.getByRole('heading', { level: 1, name: 'Mis turnos' })).toBeInTheDocument();
    expect(screen.getAllByRole('heading')).toHaveLength(1);
    expect(screen.getByText('Acá ves tus turnos. Tocá uno para ver el detalle.')).toBeInTheDocument();
  });

  it('ubica el link de volver antes del título y las acciones después', () => {
    render(
      <PageHeader
        antes={<a href="/mis-turnos">Mis turnos</a>}
        etiqueta="Panel del negocio"
        titulo="Turno TRN-ABC234"
        acciones={<button type="button">Reprogramar</button>}
      />,
    );
    const volver = screen.getByRole('link', { name: 'Mis turnos' });
    const titulo = screen.getByRole('heading', { level: 1 });
    const accion = screen.getByRole('button', { name: 'Reprogramar' });
    expect(volver.compareDocumentPosition(titulo) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
    expect(titulo.compareDocumentPosition(accion) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
    expect(screen.getByText('Panel del negocio')).toBeInTheDocument();
  });

  it('sin descripción ni acciones solo muestra el título', () => {
    const { container } = render(<PageHeader titulo="Equipo" />);
    expect(container.querySelectorAll('p')).toHaveLength(0);
    expect(screen.queryByRole('button')).not.toBeInTheDocument();
  });

  it('no tiene violaciones de accesibilidad', async () => {
    const { container } = render(
      <main>
        <PageHeader titulo="Servicios" descripcion="Acá cargás lo que ofrece tu negocio." acciones={<button type="button">Nuevo servicio</button>} />
      </main>,
    );
    await expectSinViolaciones(container);
  });
});
