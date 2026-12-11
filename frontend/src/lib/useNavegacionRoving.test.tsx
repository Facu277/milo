import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { useState } from 'react';
import { describe, expect, it } from 'vitest';
import { siguienteHabilitado, useNavegacionRoving, type OrientacionRoving } from './useNavegacionRoving';

const OPCIONES = ['Uno', 'Dos', 'Tres', 'Cuatro'];

function Grupo({ inicial = -1, deshabilitadas = [] as string[], orientacion = 'ambas' as OrientacionRoving }) {
  const [elegida, setElegida] = useState(inicial);
  const roving = useNavegacionRoving({
    opciones: OPCIONES,
    seleccionado: elegida,
    deshabilitada: (o) => deshabilitadas.includes(o),
    onSeleccionar: (_o, i) => setElegida(i),
    orientacion,
  });
  return (
    <>
      <button type="button">Antes</button>
      <div role="radiogroup" aria-label="Números">
        {OPCIONES.map((o, i) => (
          <button
            key={o}
            type="button"
            role="radio"
            aria-checked={elegida === i}
            disabled={deshabilitadas.includes(o)}
            {...roving.propsOpcion(i)}
            onClick={() => setElegida(i)}
          >
            {o}
          </button>
        ))}
      </div>
      <button type="button">Después</button>
    </>
  );
}

const radio = (nombre: string) => screen.getByRole('radio', { name: nombre });

describe('siguienteHabilitado', () => {
  it('avanza y retrocede con vuelta, salteando deshabilitadas', () => {
    const desh = (i: number) => i === 1;
    expect(siguienteHabilitado(0, 1, 4, desh)).toBe(2);
    expect(siguienteHabilitado(3, 1, 4, desh)).toBe(0);
    expect(siguienteHabilitado(2, -1, 4, desh)).toBe(0);
    expect(siguienteHabilitado(0, -1, 4, desh)).toBe(3);
    expect(siguienteHabilitado(0, 1, 4, () => true)).toBe(-1);
    expect(siguienteHabilitado(-1, 1, 0, () => false)).toBe(-1);
  });
});

describe('useNavegacionRoving — patrón radio group (ARIA APG)', () => {
  it('el grupo es un solo tab stop: la opción seleccionada', async () => {
    render(<Grupo inicial={2} />);
    expect(radio('Tres')).toHaveAttribute('tabindex', '0');
    expect(radio('Uno')).toHaveAttribute('tabindex', '-1');
    screen.getByRole('button', { name: 'Antes' }).focus();
    await userEvent.tab();
    expect(radio('Tres')).toHaveFocus();
    await userEvent.tab();
    expect(screen.getByRole('button', { name: 'Después' })).toHaveFocus();
    await userEvent.tab({ shift: true });
    expect(radio('Tres')).toHaveFocus();
  });

  it('sin selección, el tab stop es la primera opción habilitada', async () => {
    render(<Grupo deshabilitadas={['Uno']} />);
    expect(radio('Dos')).toHaveAttribute('tabindex', '0');
    expect(screen.getAllByRole('radio').filter((r) => r.getAttribute('tabindex') === '0')).toHaveLength(1);
  });

  it('flechas derecha/abajo y izquierda/arriba mueven el foco y seleccionan, con vuelta', async () => {
    render(<Grupo inicial={0} />);
    radio('Uno').focus();
    await userEvent.keyboard('{ArrowRight}');
    expect(radio('Dos')).toHaveFocus();
    expect(radio('Dos')).toHaveAttribute('aria-checked', 'true');
    expect(radio('Uno')).toHaveAttribute('aria-checked', 'false');
    expect(radio('Dos')).toHaveAttribute('tabindex', '0');
    await userEvent.keyboard('{ArrowDown}');
    expect(radio('Tres')).toHaveAttribute('aria-checked', 'true');
    await userEvent.keyboard('{ArrowUp}{ArrowLeft}');
    expect(radio('Uno')).toHaveFocus();
    await userEvent.keyboard('{ArrowLeft}');
    expect(radio('Cuatro')).toHaveFocus();
    expect(radio('Cuatro')).toHaveAttribute('aria-checked', 'true');
    await userEvent.keyboard('{ArrowRight}');
    expect(radio('Uno')).toHaveAttribute('aria-checked', 'true');
  });

  it('Home y End van a la primera y a la última opción habilitada', async () => {
    render(<Grupo inicial={1} deshabilitadas={['Cuatro']} />);
    radio('Dos').focus();
    await userEvent.keyboard('{End}');
    expect(radio('Tres')).toHaveFocus();
    expect(radio('Tres')).toHaveAttribute('aria-checked', 'true');
    await userEvent.keyboard('{Home}');
    expect(radio('Uno')).toHaveFocus();
    expect(radio('Uno')).toHaveAttribute('aria-checked', 'true');
  });

  it('saltea las opciones deshabilitadas en ambos sentidos', async () => {
    render(<Grupo inicial={0} deshabilitadas={['Dos', 'Tres']} />);
    radio('Uno').focus();
    await userEvent.keyboard('{ArrowRight}');
    expect(radio('Cuatro')).toHaveFocus();
    expect(radio('Cuatro')).toHaveAttribute('aria-checked', 'true');
    await userEvent.keyboard('{ArrowLeft}');
    expect(radio('Uno')).toHaveFocus();
  });

  it('Espacio sobre una opción enfocada la selecciona (sin mover el foco)', async () => {
    render(<Grupo />);
    radio('Uno').focus();
    await userEvent.keyboard(' ');
    expect(radio('Uno')).toHaveAttribute('aria-checked', 'true');
    expect(radio('Uno')).toHaveFocus();
  });

  it('orientación horizontal (tabs): arriba/abajo no mueven', async () => {
    render(<Grupo inicial={0} orientacion="horizontal" />);
    radio('Uno').focus();
    await userEvent.keyboard('{ArrowDown}');
    expect(radio('Uno')).toHaveFocus();
    expect(radio('Uno')).toHaveAttribute('aria-checked', 'true');
    await userEvent.keyboard('{ArrowRight}');
    expect(radio('Dos')).toHaveFocus();
  });
});
