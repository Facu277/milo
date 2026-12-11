import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { Route, Routes } from 'react-router-dom';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { api } from '../../api/client';
import { ApiError } from '../../api/errors';
import type { DatosTransferencia, Turno } from '../../api/types';
import { renderConProveedores } from '../../test/utils';
import { CheckoutPage } from './CheckoutPage';

const ID = '60000000-0000-0000-0000-000000000200';
const URL_TURNO = `/clientes/me/turnos/${ID}`;
const URL_DATOS = `/pagos/transferencia/datos/${ID}`;
const CBU = '0000003100045892104412';
const ALIAS = 'BARBERIA.NORTE.MP';

function turnoPendiente(): Turno {
  return {
    id: ID,
    codigoReserva: 'TRN-ABC234',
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
    estado: 'PENDIENTE_PAGO',
    montoArs: 15000,
    metodoPago: null,
    comprobanteUrl: null,
    // Bloqueo vigente respecto del reloj real (el contador no llega a expirar en el test).
    bloqueoExpiraEn: new Date(Date.now() + 10 * 60_000).toISOString(),
    motivoCancelacion: null,
    canceladoPor: null,
    reembolsado: false,
    esperandoDecisionCliente: false,
    reprogramable: false,
    cancelable: false,
    createdAt: new Date().toISOString(),
  };
}

function datosTransferencia(parcial: Partial<DatosTransferencia> = {}): DatosTransferencia {
  return {
    turnoId: ID,
    codigoReserva: 'TRN-ABC234',
    negocioNombre: 'Barbería & Club Norte',
    cbu: CBU,
    cbuAlias: ALIAS,
    montoArs: 15000,
    bloqueoExpiraEn: new Date(Date.now() + 10 * 60_000).toISOString(),
    ...parcial,
  };
}

function error(status: number, codigo: string, detalle: string) {
  return new ApiError({ status, codigo, titulo: 'Error', detalle });
}

/** Simula el backend: el turno pendiente y la respuesta (o el error) del GET de datos bancarios. */
function mockearGet(datos: () => Promise<{ data: DatosTransferencia }>) {
  return vi.spyOn(api, 'get').mockImplementation(((url: string) => {
    if (url === URL_TURNO) return Promise.resolve({ data: turnoPendiente() });
    if (url === URL_DATOS) return datos();
    return Promise.reject(error(404, 'RECURSO_NO_ENCONTRADO', url));
  }) as typeof api.get);
}

function renderCheckout() {
  return renderConProveedores(
    <Routes>
      <Route path="/checkout/:turnoId" element={<CheckoutPage />} />
      <Route path="/negocios/:negocioId" element={<p>Selector de horarios</p>} />
    </Routes>,
    { ruta: `/checkout/${ID}` },
  );
}

describe('<CheckoutPage /> — datos para transferencia', () => {
  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('no pide los datos bancarios hasta que el cliente elige transferencia', async () => {
    const get = mockearGet(() => Promise.resolve({ data: datosTransferencia() }));
    renderCheckout();
    await screen.findByRole('button', { name: /aprobar pago/i });
    expect(get).not.toHaveBeenCalledWith(URL_DATOS);
  });

  it('al elegir transferencia muestra CBU, alias, monto y referencia con botones para copiar', async () => {
    const get = mockearGet(() => Promise.resolve({ data: datosTransferencia() }));
    const log = vi.spyOn(console, 'log');
    const setItem = vi.spyOn(Storage.prototype, 'setItem');
    renderCheckout();
    await userEvent.click(await screen.findByRole('tab', { name: /transferencia/i }));

    expect(await screen.findByText(CBU)).toBeInTheDocument();
    expect(get).toHaveBeenCalledWith(URL_DATOS);
    expect(screen.getByText(ALIAS)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Copiar CBU' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Copiar alias' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Copiar monto' })).toBeInTheDocument();
    expect(screen.getByText('Concepto / referencia')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /enviar comprobante/i })).toBeEnabled();

    // Dato personal (Ley 25.326): ni en storage ni en la consola.
    const persistido = setItem.mock.calls.some((args) => args.some((v) => String(v).includes(CBU) || String(v).includes(ALIAS)));
    expect(persistido).toBe(false);
    expect(log.mock.calls.flat().some((v) => String(v).includes(CBU))).toBe(false);
  });

  it('con solo alias muestra el alias y omite el CBU', async () => {
    mockearGet(() => Promise.resolve({ data: datosTransferencia({ cbu: null }) }));
    renderCheckout();
    await userEvent.click(await screen.findByRole('tab', { name: /transferencia/i }));
    expect(await screen.findByText(ALIAS)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Copiar CBU' })).not.toBeInTheDocument();
  });

  it('409 TRANSFERENCIA_NO_DISPONIBLE deshabilita transferencia y deja Mercado Pago usable', async () => {
    mockearGet(() => Promise.reject(error(409, 'TRANSFERENCIA_NO_DISPONIBLE', 'El negocio no informó CBU ni alias.')));
    renderCheckout();
    const tab = await screen.findByRole('tab', { name: /transferencia/i });
    await userEvent.click(tab);

    expect(await screen.findByText(/este negocio solo acepta mercado pago/i)).toBeInTheDocument();
    expect(screen.getByRole('tab', { name: /transferencia/i })).toBeDisabled();
    expect(screen.getByRole('tab', { name: /mercado pago/i })).toHaveAttribute('aria-selected', 'true');
    expect(screen.getByRole('button', { name: /aprobar pago/i })).toBeEnabled();
    expect(screen.queryByRole('button', { name: /enviar comprobante/i })).not.toBeInTheDocument();
    expect(screen.queryByText('El negocio no informó CBU ni alias.')).not.toBeInTheDocument();
  });

  it('409 del POST del comprobante también deshabilita la transferencia', async () => {
    mockearGet(() => Promise.resolve({ data: datosTransferencia() }));
    vi.spyOn(api, 'post').mockRejectedValue(error(409, 'TRANSFERENCIA_NO_DISPONIBLE', 'El negocio no acepta transferencias.'));
    renderCheckout();
    await userEvent.click(await screen.findByRole('tab', { name: /transferencia/i }));
    await screen.findByText(CBU);
    await userEvent.upload(screen.getByLabelText(/comprobante/i), new File(['x'], 'comprobante.pdf', { type: 'application/pdf' }));
    await userEvent.click(screen.getByRole('button', { name: /enviar comprobante/i }));

    expect(await screen.findByText(/este negocio solo acepta mercado pago/i)).toBeInTheDocument();
    expect(screen.getByRole('tab', { name: /transferencia/i })).toBeDisabled();
    expect(screen.getByRole('button', { name: /aprobar pago/i })).toBeEnabled();
  });

  it('422 BLOQUEO_EXPIRADO reutiliza la vista de checkout vencido', async () => {
    mockearGet(() => Promise.reject(error(422, 'BLOQUEO_EXPIRADO', 'Venció el bloqueo.')));
    renderCheckout();
    await userEvent.click(await screen.findByRole('tab', { name: /transferencia/i }));
    expect(await screen.findByText(/se venció el tiempo para pagar/i)).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /elegir otro horario/i })).toBeInTheDocument();
  });

  it('otros errores (422 NEGOCIO_NO_DISPONIBLE) se muestran y no habilitan el envío del comprobante', async () => {
    mockearGet(() => Promise.reject(error(422, 'NEGOCIO_NO_DISPONIBLE', 'El negocio no está disponible.')));
    renderCheckout();
    await userEvent.click(await screen.findByRole('tab', { name: /transferencia/i }));
    expect(await screen.findByText('El negocio no está disponible.')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /enviar comprobante/i })).toBeDisabled();
  });
});
