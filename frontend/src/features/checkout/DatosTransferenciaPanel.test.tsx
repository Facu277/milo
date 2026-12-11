import { fireEvent, render, screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { DatosTransferencia } from '../../api/types';
import { DatosTransferenciaPanel } from './DatosTransferenciaPanel';

/** Intl separa "$" del número con un espacio no separable (U+00A0). */
const normalizar = (s: string | null) => (s ?? '').replace(/\u00a0/g, ' ');

const datosBase: DatosTransferencia = {
  turnoId: '60000000-0000-0000-0000-000000000200',
  codigoReserva: 'TRN-ABC234',
  negocioNombre: 'Barbería & Club Norte',
  cbu: '0000003100045892104412',
  cbuAlias: 'BARBERIA.NORTE.MP',
  montoArs: 15000,
  bloqueoExpiraEn: '2026-12-11T10:15:00-03:00',
};

function instalarPortapapeles(writeText: (texto: string) => Promise<void>) {
  Object.defineProperty(navigator, 'clipboard', { value: { writeText }, configurable: true });
}

describe('<DatosTransferenciaPanel />', () => {
  let writeText: ReturnType<typeof vi.fn<(texto: string) => Promise<void>>>;

  beforeEach(() => {
    writeText = vi.fn<(texto: string) => Promise<void>>().mockResolvedValue(undefined);
    instalarPortapapeles(writeText);
  });
  afterEach(() => {
    Reflect.deleteProperty(navigator, 'clipboard');
  });

  it('muestra negocio, CBU, alias, monto en ARS y el código de reserva como referencia', () => {
    render(<DatosTransferenciaPanel datos={datosBase} />);
    expect(screen.getByRole('heading', { name: /datos para transferir a barbería & club norte/i })).toBeInTheDocument();
    expect(screen.getByText('0000003100045892104412')).toBeInTheDocument();
    expect(screen.getByText('BARBERIA.NORTE.MP')).toBeInTheDocument();
    expect(screen.getByText((_, el) => el?.classList.contains('font-semibold') === true && normalizar(el.textContent) === '$ 15.000,00')).toBeInTheDocument();
    expect(screen.getByText('Concepto / referencia')).toBeInTheDocument();
    expect(screen.getAllByText('TRN-ABC234').length).toBeGreaterThan(0);
    expect(screen.getByRole('button', { name: 'Copiar CBU' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Copiar alias' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Copiar monto' })).toBeInTheDocument();
  });

  it('si el negocio solo informó alias no muestra la fila ni el botón del CBU', () => {
    render(<DatosTransferenciaPanel datos={{ ...datosBase, cbu: null }} />);
    expect(screen.queryByText('CBU')).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Copiar CBU' })).not.toBeInTheDocument();
    expect(screen.getByText('BARBERIA.NORTE.MP')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Copiar alias' })).toBeInTheDocument();
  });

  it('si solo informó CBU no muestra el alias', () => {
    render(<DatosTransferenciaPanel datos={{ ...datosBase, cbuAlias: null }} />);
    expect(screen.queryByText('Alias')).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Copiar alias' })).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Copiar CBU' })).toBeInTheDocument();
  });

  it('copia CBU, alias y monto al portapapeles y lo confirma de forma accesible', async () => {
    render(<DatosTransferenciaPanel datos={datosBase} />);

    fireEvent.click(screen.getByRole('button', { name: 'Copiar CBU' }));
    expect(await screen.findByRole('button', { name: 'CBU: copiado' })).toBeInTheDocument();
    expect(writeText).toHaveBeenLastCalledWith('0000003100045892104412');
    expect(screen.getByText('CBU copiado al portapapeles.')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Copiar alias' }));
    expect(await screen.findByRole('button', { name: 'alias: copiado' })).toBeInTheDocument();
    expect(writeText).toHaveBeenLastCalledWith('BARBERIA.NORTE.MP');

    fireEvent.click(screen.getByRole('button', { name: 'Copiar monto' }));
    expect(await screen.findByRole('button', { name: 'monto: copiado' })).toBeInTheDocument();
    // Listo para pegar en el importe de una app bancaria: sin "$" ni separador de miles.
    expect(writeText).toHaveBeenLastCalledWith('15000,00');
  });

  it('si el portapapeles falla avisa que hay que copiar a mano, sin romper la vista', async () => {
    writeText.mockRejectedValue(new Error('NotAllowedError'));
    render(<DatosTransferenciaPanel datos={datosBase} />);
    fireEvent.click(screen.getByRole('button', { name: 'Copiar CBU' }));
    expect(await screen.findByText(/no pudimos copiar el cbu/i)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Copiar CBU' })).toBeInTheDocument();
  });

  it('si el navegador no tiene API de portapapeles también avisa', async () => {
    Reflect.deleteProperty(navigator, 'clipboard');
    render(<DatosTransferenciaPanel datos={datosBase} />);
    fireEvent.click(screen.getByRole('button', { name: 'Copiar alias' }));
    expect(await screen.findByText(/no pudimos copiar el alias/i)).toBeInTheDocument();
  });
});
