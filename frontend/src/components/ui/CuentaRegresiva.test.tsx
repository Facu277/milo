import { act, render, screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { CuentaRegresiva } from './CuentaRegresiva';

describe('<CuentaRegresiva />', () => {
  beforeEach(() => {
    vi.useFakeTimers();
    vi.setSystemTime(new Date('2026-12-11T13:00:00Z'));
  });
  afterEach(() => {
    vi.useRealTimers();
  });

  it('muestra 15:00 y descuenta cada segundo según bloqueoExpiraEn', () => {
    render(<CuentaRegresiva bloqueoExpiraEn="2026-12-11T10:15:00-03:00" />);
    expect(screen.getByTestId('cuenta-regresiva')).toHaveTextContent('15:00');
    act(() => {
      vi.advanceTimersByTime(1000);
    });
    expect(screen.getByTestId('cuenta-regresiva')).toHaveTextContent('14:59');
    act(() => {
      vi.advanceTimersByTime(4 * 60 * 1000);
    });
    expect(screen.getByTestId('cuenta-regresiva')).toHaveTextContent('10:59');
  });

  it('avisa una sola vez al llegar a 00:00', () => {
    const onExpirar = vi.fn();
    render(<CuentaRegresiva bloqueoExpiraEn="2026-12-11T10:00:05-03:00" onExpirar={onExpirar} />);
    expect(screen.getByTestId('cuenta-regresiva')).toHaveTextContent('00:05');
    act(() => {
      vi.advanceTimersByTime(5000);
    });
    expect(screen.getByTestId('cuenta-regresiva')).toHaveTextContent('00:00');
    act(() => {
      vi.advanceTimersByTime(3000);
    });
    expect(onExpirar).toHaveBeenCalledTimes(1);
  });

  it('si la reserva ya venció en el servidor, expira de inmediato', () => {
    const onExpirar = vi.fn();
    render(<CuentaRegresiva bloqueoExpiraEn="2026-12-11T09:50:00-03:00" onExpirar={onExpirar} />);
    expect(screen.getByTestId('cuenta-regresiva')).toHaveTextContent('00:00');
    expect(onExpirar).toHaveBeenCalledTimes(1);
  });

  it('expone el tiempo como role="timer" en color de advertencia', () => {
    render(<CuentaRegresiva bloqueoExpiraEn="2026-12-11T10:15:00-03:00" />);
    expect(screen.getByRole('timer')).toHaveAccessibleName('Tiempo restante para pagar: 15:00');
  });

  it('avisa a los lectores de pantalla solo al cruzar los umbrales de 5 y 1 minuto', () => {
    render(<CuentaRegresiva bloqueoExpiraEn="2026-12-11T10:05:30-03:00" />);
    const aviso = screen.getByTestId('aviso-tiempo');
    expect(aviso).toHaveAttribute('aria-live', 'assertive');
    expect(aviso).toBeEmptyDOMElement();
    act(() => {
      vi.advanceTimersByTime(31_000);
    });
    expect(aviso).toHaveTextContent('Quedan menos de 5 minutos para completar el pago.');
    act(() => {
      vi.advanceTimersByTime(4 * 60_000);
    });
    expect(aviso).toHaveTextContent('Queda menos de 1 minuto para completar el pago.');
  });
});
