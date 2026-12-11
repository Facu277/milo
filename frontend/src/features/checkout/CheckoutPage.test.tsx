import { screen, waitFor, within } from '@testing-library/react';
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
    const volver = screen.getByRole('link', { name: /elegir un horario nuevo en barbería & club norte/i });
    expect(volver).toHaveAttribute('href', '/negocios/n1?servicio=s1&fecha=2026-12-14');
    // El aviso recibe el foco para que el lector lo lea.
    await waitFor(() => expect(screen.getByRole('alert').parentElement).toHaveFocus());
  });

  it('otros errores (422 NEGOCIO_NO_DISPONIBLE) se muestran y no habilitan el envío del comprobante', async () => {
    mockearGet(() => Promise.reject(error(422, 'NEGOCIO_NO_DISPONIBLE', 'El negocio no está disponible.')));
    renderCheckout();
    await userEvent.click(await screen.findByRole('tab', { name: /transferencia/i }));
    expect(await screen.findByText('El negocio no está disponible.')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /enviar comprobante/i })).toBeDisabled();
  });
});

describe('<CheckoutPage /> — pestañas Mercado Pago / Transferencia (ARIA APG tabs)', () => {
  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('un solo tab stop; flechas izquierda/derecha cambian de pestaña con vuelta; Home/End', async () => {
    mockearGet(() => Promise.resolve({ data: datosTransferencia() }));
    renderCheckout();
    const mp = await screen.findByRole('tab', { name: /mercado pago/i });
    const tr = screen.getByRole('tab', { name: /transferencia/i });
    expect(screen.getByRole('tablist')).toHaveAttribute('aria-orientation', 'horizontal');
    expect(mp).toHaveAttribute('tabindex', '0');
    expect(tr).toHaveAttribute('tabindex', '-1');

    mp.focus();
    await userEvent.keyboard('{ArrowRight}');
    expect(tr).toHaveFocus();
    expect(tr).toHaveAttribute('aria-selected', 'true');
    expect(tr).toHaveAttribute('tabindex', '0');
    expect(mp).toHaveAttribute('tabindex', '-1');
    expect(screen.getByRole('tabpanel', { name: /transferencia/i })).toBeInTheDocument();

    await userEvent.keyboard('{ArrowRight}');
    expect(mp).toHaveFocus();
    expect(screen.getByRole('tabpanel', { name: /mercado pago/i })).toBeInTheDocument();
    await userEvent.keyboard('{ArrowLeft}');
    expect(tr).toHaveFocus();
    await userEvent.keyboard('{Home}');
    expect(mp).toHaveFocus();
    expect(mp).toHaveAttribute('aria-selected', 'true');
    await userEvent.keyboard('{End}');
    expect(tr).toHaveFocus();
    expect(tr).toHaveAttribute('aria-selected', 'true');
  });

  it('con 409 TRANSFERENCIA_NO_DISPONIBLE las flechas saltean la pestaña deshabilitada', async () => {
    mockearGet(() => Promise.reject(error(409, 'TRANSFERENCIA_NO_DISPONIBLE', 'El negocio no informó CBU ni alias.')));
    renderCheckout();
    const tr = await screen.findByRole('tab', { name: /transferencia/i });
    tr.focus();
    await userEvent.keyboard('{Enter}');
    expect(await screen.findByText(/este negocio solo acepta mercado pago/i)).toBeInTheDocument();
    const mp = screen.getByRole('tab', { name: /mercado pago/i });
    expect(mp).toHaveAttribute('tabindex', '0');
    // La pestaña enfocada quedó deshabilitada: el foco pasa a Mercado Pago en vez de perderse.
    await waitFor(() => expect(mp).toHaveFocus());
    await userEvent.keyboard('{ArrowRight}');
    expect(mp).toHaveFocus();
    await userEvent.keyboard('{End}');
    expect(mp).toHaveFocus();
    expect(mp).toHaveAttribute('aria-selected', 'true');
    expect(screen.getByRole('tab', { name: /transferencia/i })).toBeDisabled();
  });
});


describe('<CheckoutPage /> — cancelar la reserva antes de pagar', () => {
  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('pide confirmación y "No, seguir con el pago" no cancela nada', async () => {
    mockearGet(() => Promise.resolve({ data: datosTransferencia() }));
    const post = vi.spyOn(api, 'post');
    renderCheckout();
    const user = userEvent.setup();

    await user.click(await screen.findByRole('button', { name: 'Cancelar reserva' }));
    const dialogo = await screen.findByRole('dialog', { name: '¿Cancelar esta reserva?' });
    expect(dialogo).toHaveTextContent('No se te cobra nada porque todavía no pagaste.');

    await user.click(screen.getByRole('button', { name: 'No, seguir con el pago' }));
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
    expect(post).not.toHaveBeenCalled();
    expect(screen.getByRole('heading', { name: 'Pagá tu reserva' })).toBeInTheDocument();
  });

  it('al confirmar cancela el checkout sin cuerpo y vuelve al selector de horarios', async () => {
    mockearGet(() => Promise.resolve({ data: datosTransferencia() }));
    const post = vi.spyOn(api, 'post').mockResolvedValue({
      data: { ...turnoPendiente(), estado: 'CANCELADO', canceladoPor: 'CLIENTE', bloqueoExpiraEn: null },
    });
    renderCheckout();
    const user = userEvent.setup();

    await user.click(await screen.findByRole('button', { name: 'Cancelar reserva' }));
    await user.click(await screen.findByRole('button', { name: 'Sí, cancelar reserva' }));

    expect(await screen.findByText('Selector de horarios')).toBeInTheDocument();
    expect(post).toHaveBeenCalledTimes(1);
    expect(post).toHaveBeenCalledWith(`${URL_TURNO}/cancelar`);
  });

  it('si el backend rechaza la cancelación, el error se ve dentro del diálogo y no se navega', async () => {
    mockearGet(() => Promise.resolve({ data: datosTransferencia() }));
    vi.spyOn(api, 'post').mockRejectedValue(error(422, 'TRANSICION_ESTADO_INVALIDA', 'El turno ya no está pendiente de pago.'));
    renderCheckout();
    const user = userEvent.setup();

    await user.click(await screen.findByRole('button', { name: 'Cancelar reserva' }));
    await user.click(await screen.findByRole('button', { name: 'Sí, cancelar reserva' }));

    const dialogo = await screen.findByRole('dialog');
    expect(await within(dialogo).findByText('El turno ya no está pendiente de pago.')).toBeInTheDocument();
    expect(screen.queryByText('Selector de horarios')).not.toBeInTheDocument();
  });
});
