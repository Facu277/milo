import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { Route, Routes } from 'react-router-dom';
import { afterEach, describe, expect, it, vi } from 'vitest';
import type { Disponibilidad, NegocioPublico, ServicioPublico } from '../../api/types';
import { sessionStore } from '../../auth/session';
import { formatFechaLarga, hoyArgentina, sumarDias } from '../../lib/format';
import { iniciarSesionComo, renderConProveedores, stubGet } from '../../test/utils';
import { ReservarPage } from './ReservarPage';

const NEGOCIO: NegocioPublico = {
  id: '10000000-0000-0000-0000-000000000001',
  nombre: 'Barbería & Club Norte',
  rubro: 'Barbería',
  descripcion: null,
  direccionLocal: 'Calle Gorriti 4520, Palermo, CABA, Argentina',
  telefono: null,
  email: null,
};
const CORTE: ServicioPublico = { id: 's1', nombre: 'Corte Clásico', descripcion: null, especializacion: null, montoArs: 15000, duracionMinutos: 50 };
const BARBA: ServicioPublico = { id: 's2', nombre: 'Arreglo de barba', descripcion: null, especializacion: null, montoArs: 9000, duracionMinutos: 30 };
const BASE = `/publico/negocios/${NEGOCIO.id}`;

function slots(fecha: string): Disponibilidad {
  return {
    negocioId: NEGOCIO.id,
    servicioId: CORTE.id,
    servicioNombre: CORTE.nombre,
    fecha,
    slots: [
      { empleadoId: 'e1', empleadoNombre: 'Lucas Sosa', horaInicio: '10:00:00', horaFin: '10:50:00', duracionMinutos: 50 },
      { empleadoId: 'e1', empleadoNombre: 'Lucas Sosa', horaInicio: '11:00:00', horaFin: '11:50:00', duracionMinutos: 50 },
      { empleadoId: 'e1', empleadoNombre: 'Lucas Sosa', horaInicio: '12:00:00', horaFin: '12:50:00', duracionMinutos: 50 },
    ],
  };
}

function renderReserva(query: string, estado?: unknown) {
  iniciarSesionComo('CLIENTE');
  stubGet({
    [BASE]: NEGOCIO,
    [`${BASE}/servicios`]: [CORTE, BARBA],
    [`${BASE}/servicios/${CORTE.id}/empleados`]: [{ id: 'e1', nombreCompleto: 'Lucas Sosa', especializacion: null }],
    [`${BASE}/servicios/${BARBA.id}/empleados`]: [{ id: 'e1', nombreCompleto: 'Lucas Sosa', especializacion: null }],
    [`${BASE}/servicios/${CORTE.id}/disponibilidad`]: (c?: { params?: Record<string, unknown> }) => slots(String(c?.params?.fecha)),
    [`${BASE}/servicios/${BARBA.id}/disponibilidad`]: (c?: { params?: Record<string, unknown> }) => slots(String(c?.params?.fecha)),
  });
  return renderConProveedores(
    <Routes>
      <Route path="/negocios/:negocioId" element={<ReservarPage />} />
    </Routes>,
    { ruta: `/negocios/${NEGOCIO.id}?${query}`, estado },
  );
}

const grupo = (nombre: string) => screen.getByRole('radiogroup', { name: nombre });
const conTabStop = (g: HTMLElement) => within(g).getAllByRole('radio').filter((r) => r.tabIndex === 0);

describe('<ReservarPage /> — grupos de opciones con roving tabindex (ARIA APG radio group)', () => {
  afterEach(() => {
    vi.restoreAllMocks();
    sessionStore.cerrar();
  });

  it('cada grupo (servicio, prestador, día, horario) es un único tab stop', async () => {
    const hoy = hoyArgentina();
    renderReserva(`servicio=${CORTE.id}&fecha=${hoy}&hora=11:00:00&empleado=e1`);
    await screen.findByRole('radio', { name: /11:00/ });
    for (const nombre of ['Servicio', 'Prestador', 'Día', 'Horario']) {
      const tabStops = conTabStop(grupo(nombre));
      expect(tabStops, nombre).toHaveLength(1);
      expect(tabStops[0], nombre).toHaveAttribute('aria-checked', 'true');
    }
  });

  it('Tab recorre grupo por grupo: entra en la opción marcada y sale al siguiente control', async () => {
    const hoy = hoyArgentina();
    renderReserva(`servicio=${CORTE.id}&fecha=${hoy}&hora=11:00:00&empleado=e1`);
    await screen.findByRole('radio', { name: /11:00/ });
    within(grupo('Servicio')).getByRole('radio', { name: /corte clásico/i }).focus();
    await userEvent.tab();
    expect(within(grupo('Prestador')).getByRole('radio', { name: /lucas sosa/i })).toHaveFocus();
    // El calendario tiene su navegación de meses ("Mes anterior" está deshabilitado en el mes actual).
    await userEvent.tab();
    expect(screen.getByRole('button', { name: 'Mes siguiente' })).toHaveFocus();
    await userEvent.tab();
    expect(within(grupo('Día')).getByRole('radio', { name: /^Hoy, / })).toHaveFocus();
  });

  it('servicio: las flechas mueven y seleccionan (con vuelta)', async () => {
    renderReserva(`servicio=${CORTE.id}&fecha=${hoyArgentina()}`);
    const corte = await screen.findByRole('radio', { name: /corte clásico/i });
    corte.focus();
    await userEvent.keyboard('{ArrowDown}');
    const barba = screen.getByRole('radio', { name: /arreglo de barba/i });
    expect(barba).toHaveFocus();
    await waitFor(() => expect(barba).toHaveAttribute('aria-checked', 'true'));
    expect(corte).toHaveAttribute('aria-checked', 'false');
    await userEvent.keyboard('{ArrowRight}');
    expect(corte).toHaveFocus();
    await waitFor(() => expect(corte).toHaveAttribute('aria-checked', 'true'));
  });

  it('día: flecha derecha elige el día siguiente y End el último; horario: flechas recorren los horarios', async () => {
    const hoy = hoyArgentina();
    renderReserva(`servicio=${CORTE.id}&fecha=${hoy}&empleado=e1`);
    const hoyRadio = await screen.findByRole('radio', { name: /^Hoy, / });
    hoyRadio.focus();
    await userEvent.keyboard('{ArrowRight}');
    // Mañana puede caer en el mes siguiente: el calendario cambia de mes y lo enfoca igual.
    const manana = await within(grupo('Día')).findByRole('radio', { name: formatFechaLarga(sumarDias(hoy, 1)) });
    await waitFor(() => expect(manana).toHaveFocus());
    await waitFor(() => expect(manana).toHaveAttribute('aria-checked', 'true'));
    await userEvent.keyboard('{End}');
    const ultimo = within(grupo('Día')).getAllByRole('radio').at(-1)!;
    expect(ultimo).toHaveFocus();
    await waitFor(() => expect(ultimo).toHaveAttribute('aria-checked', 'true'));

    const diez = await screen.findByRole('radio', { name: /10:00/ });
    // Sin horario elegido, el tab stop del grupo es el primero.
    expect(diez).toHaveAttribute('tabindex', '0');
    diez.focus();
    await userEvent.keyboard('{ArrowRight}');
    const once = screen.getByRole('radio', { name: /11:00/ });
    expect(once).toHaveFocus();
    await waitFor(() => expect(once).toHaveAttribute('aria-checked', 'true'));
    await userEvent.keyboard('{ArrowUp}{ArrowUp}');
    const doce = screen.getByRole('radio', { name: /12:00/ });
    expect(doce).toHaveFocus();
    await waitFor(() => expect(doce).toHaveAttribute('aria-checked', 'true'));
    expect(screen.getByRole('button', { name: /reservar y pagar/i })).toBeEnabled();
  });
});

describe('<ReservarPage /> — vuelta desde un checkout vencido', () => {
  afterEach(() => {
    vi.restoreAllMocks();
    sessionStore.cerrar();
  });

  it('el aviso "Se venció el tiempo para pagar" es una alerta y recibe el foco', async () => {
    renderReserva(`servicio=${CORTE.id}&fecha=${hoyArgentina()}`, { aviso: 'Pasaron los 10 minutos para completar el pago y el horario se liberó.' });
    const alerta = await screen.findByRole('alert');
    expect(alerta).toHaveTextContent('Se venció el tiempo para pagar');
    await waitFor(() => expect(alerta.parentElement).toHaveFocus());
    // El selector queda con el mismo servicio y día para elegir un horario nuevo.
    expect(await screen.findByRole('radio', { name: /corte clásico/i })).toHaveAttribute('aria-checked', 'true');
    expect(screen.getByRole('radio', { name: /^Hoy, / })).toHaveAttribute('aria-checked', 'true');
  });

  it('tras cancelar la reserva muestra "Cancelaste la reserva" como aviso informativo con foco', async () => {
    renderReserva(`servicio=${CORTE.id}&fecha=${hoyArgentina()}`, {
      aviso: 'El horario quedó libre y no se te cobró nada.',
      tituloAviso: 'Cancelaste la reserva',
      tipoAviso: 'info',
    });
    const titulo = await screen.findByText('Cancelaste la reserva');
    expect(screen.queryByText('Se venció el tiempo para pagar')).not.toBeInTheDocument();
    expect(screen.getByText('El horario quedó libre y no se te cobró nada.')).toBeInTheDocument();
    await waitFor(() => expect(titulo.closest('[tabindex="-1"]')).toHaveFocus());
  });
});

