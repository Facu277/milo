import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { useState } from 'react';
import { describe, expect, it } from 'vitest';
import { expectSinViolaciones } from '../../test/axe';
import { formatFechaLarga } from '../../lib/format';
import { CalendarioDias } from './CalendarioDias';

const HOY = '2026-12-13';

function Controlado({ inicial = HOY }: { inicial?: string }) {
  const [fecha, setFecha] = useState(inicial);
  return (
    <>
      <CalendarioDias fecha={fecha} onFecha={setFecha} hoy={HOY} />
      <output data-testid="elegida">{fecha}</output>
    </>
  );
}

const dias = () => screen.getByRole('radiogroup', { name: 'Día' });

describe('<CalendarioDias />', () => {
  it('muestra el mes de la fecha elegida y solo ofrece como opción los días reservables', () => {
    render(<Controlado />);
    expect(screen.getByText('Diciembre de 2026')).toBeInTheDocument();
    // 13 al 31 de diciembre: los días 1 a 12 ya pasaron y no son opciones.
    expect(within(dias()).getAllByRole('radio')).toHaveLength(19);
    expect(within(dias()).getByRole('radio', { name: /^Hoy, / })).toHaveAttribute('aria-checked', 'true');
    expect(screen.getByRole('button', { name: 'Mes anterior' })).toBeDisabled();
  });

  it('un clic elige el día y el siguiente mes se abre con el botón', async () => {
    render(<Controlado />);
    await userEvent.click(within(dias()).getByRole('radio', { name: formatFechaLarga('2026-12-20') }));
    expect(screen.getByTestId('elegida')).toHaveTextContent('2026-12-20');
    await userEvent.click(screen.getByRole('button', { name: 'Mes siguiente' }));
    expect(screen.getByText('Enero de 2027')).toBeInTheDocument();
    expect(within(dias()).getAllByRole('radio')).toHaveLength(31);
  });

  it('teclado: flecha abajo salta una semana, AvPág pasa al mes siguiente y el foco acompaña', async () => {
    render(<Controlado inicial="2026-12-28" />);
    within(dias()).getByRole('radio', { name: formatFechaLarga('2026-12-28') }).focus();
    await userEvent.keyboard('{ArrowDown}');
    expect(screen.getByTestId('elegida')).toHaveTextContent('2027-01-04');
    expect(screen.getByText('Enero de 2027')).toBeInTheDocument();
    expect(within(dias()).getByRole('radio', { name: formatFechaLarga('2027-01-04') })).toHaveFocus();
    await userEvent.keyboard('{PageDown}');
    expect(screen.getByTestId('elegida')).toHaveTextContent('2027-02-01');
  });

  it('no deja pasar del último día reservable (60 días desde hoy)', async () => {
    render(<Controlado inicial="2027-02-10" />);
    // Hoy + 59 = 10/02/2027: es el último habilitado; el mes siguiente no existe.
    expect(within(dias()).getAllByRole('radio').at(-1)).toHaveAccessibleName(formatFechaLarga('2027-02-10'));
    expect(screen.getByRole('button', { name: 'Mes siguiente' })).toBeDisabled();
    within(dias()).getByRole('radio', { name: formatFechaLarga('2027-02-10') }).focus();
    await userEvent.keyboard('{ArrowRight}');
    expect(screen.getByTestId('elegida')).toHaveTextContent('2027-02-10');
  });

  it('sin violaciones de accesibilidad', async () => {
    const { container } = render(<Controlado />);
    await expectSinViolaciones(container);
  });
});
