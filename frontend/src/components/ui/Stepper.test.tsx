import { render, screen, within } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { expectSinViolaciones } from '../../test/axe';
import { PASOS_RESERVA } from './pasos';
import { Stepper } from './Stepper';

describe('<Stepper />', () => {
  it('muestra "Paso N de 4" con la instrucción del paso actual', () => {
    render(<Stepper pasos={PASOS_RESERVA} actual={3} />);
    const grupo = screen.getByRole('group', { name: 'Pasos de la reserva' });
    expect(grupo).toHaveTextContent('Paso 3 de 4');
    expect(grupo).toHaveTextContent('Elegí el día y el horario');
  });

  it('marca el paso actual con aria-current="step" y anuncia los completados', () => {
    render(<Stepper pasos={PASOS_RESERVA} actual={2} />);
    const pasos = within(screen.getByRole('list')).getAllByRole('listitem');
    expect(pasos).toHaveLength(4);
    expect(pasos[1]).toHaveAttribute('aria-current', 'step');
    expect(pasos[1]).toHaveTextContent('Prestador (paso actual)');
    expect(pasos[0]).toHaveTextContent('Servicio (completado)');
    expect(pasos[0]).not.toHaveAttribute('aria-current');
    expect(pasos[2]).not.toHaveTextContent('completado');
    expect(pasos[3]).not.toHaveAttribute('aria-current');
  });

  it('acota el paso al rango válido (el pago es el último paso)', () => {
    render(<Stepper pasos={PASOS_RESERVA} actual={9} />);
    expect(screen.getByRole('group')).toHaveTextContent('Paso 4 de 4');
    expect(screen.getByText(/^Pago/).closest('li')).toHaveAttribute('aria-current', 'step');
  });

  it('no tiene violaciones de accesibilidad', async () => {
    const { container } = render(
      <main>
        <Stepper pasos={PASOS_RESERVA} actual={1} />
      </main>,
    );
    await expectSinViolaciones(container);
  });
});
