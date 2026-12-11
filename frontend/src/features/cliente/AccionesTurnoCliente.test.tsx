import { screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { Turno } from '../../api/types';
import { renderConProveedores } from '../../test/utils';
import { AccionesTurnoCliente } from './AccionesTurnoCliente';

const turnoBase: Turno = {
  id: '60000000-0000-0000-0000-000000000104',
  codigoReserva: 'TRN-104',
  negocioId: 'n1',
  negocioNombre: 'Barbería & Club Norte',
  servicioId: 's1',
  servicioNombre: 'Corte Clásico + Barba',
  empleadoId: 'e1',
  empleadoNombre: 'Lucas Sosa',
  clienteId: 'c1',
  clienteNombre: 'Juan Ignacio Pérez',
  fecha: '2026-12-14',
  horaInicio: '11:00:00',
  horaFin: '11:50:00',
  lugar: 'Calle Gorriti 4520, Palermo, CABA, Argentina',
  estado: 'CONFIRMADO',
  montoArs: 16500,
  metodoPago: 'MERCADO_PAGO',
  comprobanteUrl: null,
  bloqueoExpiraEn: null,
  motivoCancelacion: null,
  canceladoPor: null,
  reembolsado: false,
  esperandoDecisionCliente: false,
  reprogramable: true,
  cancelable: true,
  createdAt: '2026-12-10T09:51:51-03:00',
};

const INICIO = Date.parse('2026-12-14T11:00:00-03:00');
const HORA = 3_600_000;

describe('<AccionesTurnoCliente /> — regla de 48 hs', () => {
  beforeEach(() => {
    vi.useFakeTimers({ toFake: ['Date', 'setInterval', 'clearInterval'] });
  });
  afterEach(() => {
    vi.useRealTimers();
  });

  it('con 72 hs de anticipación ofrece reprogramar y cancelar', () => {
    vi.setSystemTime(INICIO - 72 * HORA);
    renderConProveedores(<AccionesTurnoCliente turno={turnoBase} />);
    expect(screen.getByRole('link', { name: /reprogramar/i })).toHaveAttribute('href', `/mis-turnos/${turnoBase.id}/reprogramar`);
    expect(screen.getByRole('link', { name: /cancelar turno/i })).toHaveAttribute('href', `/mis-turnos/${turnoBase.id}/cancelar`);
    expect(screen.queryByText(/menos de 48 hs/i)).not.toBeInTheDocument();
  });

  it('a menos de 48 hs deshabilita reprogramar y avisa que no hay devolución', () => {
    vi.setSystemTime(INICIO - 47 * HORA);
    renderConProveedores(<AccionesTurnoCliente turno={turnoBase} />);
    const boton = screen.getByRole('button', { name: /reprogramar/i });
    expect(boton).toBeDisabled();
    expect(screen.queryByRole('link', { name: /reprogramar/i })).not.toBeInTheDocument();
    expect(screen.getByText(/faltan menos de 48 hs/i)).toHaveTextContent('no se devuelve el dinero');
    // Cancelar sigue disponible (sin devolución).
    expect(screen.getByRole('link', { name: /cancelar turno/i })).toBeInTheDocument();
  });

  it('respeta reprogramable=false del backend aunque falten más de 48 hs', () => {
    vi.setSystemTime(INICIO - 72 * HORA);
    renderConProveedores(<AccionesTurnoCliente turno={{ ...turnoBase, reprogramable: false }} />);
    expect(screen.getByRole('button', { name: /reprogramar/i })).toBeDisabled();
  });

  it('tras una emergencia del prestador ofrece reprogramar sin cargo o reembolso del 100 % aunque falten < 48 hs', () => {
    vi.setSystemTime(INICIO - 3 * HORA);
    renderConProveedores(
      <AccionesTurnoCliente
        // Contrato real: el turno sigue CONFIRMADO con canceladoPor hasta que el cliente decide.
        turno={{ ...turnoBase, estado: 'CONFIRMADO', canceladoPor: 'EMPLEADO', motivoCancelacion: 'Corte de luz', esperandoDecisionCliente: true, reprogramable: true, cancelable: true }}
      />,
    );
    expect(screen.getByText(/motivo: corte de luz/i)).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /reprogramar sin cargo/i })).toHaveAttribute('href', `/mis-turnos/${turnoBase.id}/reprogramar`);
    expect(screen.getByRole('link', { name: /reembolso del 100/i })).toHaveAttribute('href', `/mis-turnos/${turnoBase.id}/cancelar-con-reembolso`);
  });

  it('un turno pendiente de pago muestra el contador y "Continuar pago"', () => {
    vi.setSystemTime(Date.parse('2026-12-11T10:05:00-03:00'));
    renderConProveedores(<AccionesTurnoCliente turno={{ ...turnoBase, estado: 'PENDIENTE_PAGO', bloqueoExpiraEn: '2026-12-11T10:15:00-03:00' }} />);
    expect(screen.getByRole('timer')).toHaveTextContent('10:00');
    expect(screen.getByRole('link', { name: /continuar pago/i })).toHaveAttribute('href', `/checkout/${turnoBase.id}`);
  });
});
