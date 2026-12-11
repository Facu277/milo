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

  it('muestra 10:00 y descuenta cada segundo según bloqueoExpiraEn', () => {
    render(<CuentaRegresiva bloqueoExpiraEn="2026-12-11T10:10:00-03:00" />);
    expect(screen.getByTestId('cuenta-regresiva')).toHaveTextContent('10:00');
    act(() => {
      vi.advanceTimersByTime(1000);
    });
    expect(screen.getByTestId('cuenta-regresiva')).toHaveTextContent('09:59');
    act(() => {
      vi.advanceTimersByTime(4 * 60 * 1000);
    });
    expect(screen.getByTestId('cuenta-regresiva')).toHaveTextContent('05:59');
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
    render(<CuentaRegresiva bloqueoExpiraEn="2026-12-11T10:10:00-03:00" />);
    expect(screen.getByRole('timer')).toHaveAccessibleName('Tiempo restante para pagar: 10:00');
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

  it('al empezar anuncia el límite (WCAG 2.2.1) en una región polite, después de montarse', () => {
    render(<CuentaRegresiva bloqueoExpiraEn="2026-12-11T10:10:00-03:00" />);
    const inicio = screen.getByTestId('aviso-inicio');
    expect(inicio).toHaveAttribute('aria-live', 'polite');
    // Vacía al montarse: si el texto llega junto con la región, NVDA no lo anuncia.
    expect(inicio).toBeEmptyDOMElement();
    act(() => {
      vi.advanceTimersByTime(600);
    });
    expect(inicio).toHaveTextContent('Tenés 10 minutos para completar el pago.');
    expect(screen.getByTestId('aviso-tiempo')).toBeEmptyDOMElement();
    // No se repite cada segundo ni cambia con el contador.
    act(() => {
      vi.advanceTimersByTime(2 * 60_000);
    });
    expect(inicio).toHaveTextContent('Tenés 10 minutos para completar el pago.');
  });

  it('si al entrar quedan 5 minutos o menos, no hay aviso inicial: se anuncia el umbral', () => {
    render(<CuentaRegresiva bloqueoExpiraEn="2026-12-11T10:03:00-03:00" />);
    act(() => {
      vi.advanceTimersByTime(600);
    });
    expect(screen.getByTestId('aviso-inicio')).toBeEmptyDOMElement();
    expect(screen.getByTestId('aviso-tiempo')).toHaveTextContent('Quedan menos de 5 minutos para completar el pago.');
  });

  it('al vencer, la región assertive anuncia "Se venció el tiempo para pagar."', () => {
    render(<CuentaRegresiva bloqueoExpiraEn="2026-12-11T10:00:05-03:00" />);
    act(() => {
      vi.advanceTimersByTime(6000);
    });
    expect(screen.getByTestId('aviso-tiempo')).toHaveTextContent('Se venció el tiempo para pagar.');
  });
});
