import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { Route, Routes } from 'react-router-dom';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { api } from '../api/client';
import type { DatosTransferencia, Disponibilidad, ExportacionDatos, NegocioPublico, Notificacion, Pagina, Turno } from '../api/types';
import { sessionStore } from '../auth/session';
import { AppLayout } from '../components/layout/AppLayout';
import { LoginPage } from '../features/auth/LoginPage';
import { RegistroClientePage } from '../features/auth/RegistroClientePage';
import { CheckoutPage } from '../features/checkout/CheckoutPage';
import { MisTurnosPage } from '../features/cliente/MisTurnosPage';
import { BandejaPage } from '../features/notificaciones/BandejaPage';
import { PrivacidadPage } from '../features/privacidad/PrivacidadPage';
import { NegociosPage } from '../features/publico/NegociosPage';
import { ReservarPage } from '../features/publico/ReservarPage';
import { hoyArgentina } from '../lib/format';
import { expectSinViolaciones } from './axe';
import { iniciarSesionComo, renderConProveedores, stubGet } from './utils';

/**
 * Auditoría automática (axe-core) de las pantallas principales de Milo. Los formularios ABM del
 * ADMIN (servicios, equipo y franjas de agenda) se auditan en sus propios tests de features/admin.
 * El contraste de color no se puede evaluar en jsdom (ver docs/07_accesibilidad_frontend.md).
 */

const NEGOCIO: NegocioPublico = {
  id: '10000000-0000-0000-0000-000000000001',
  nombre: 'Barbería & Club Norte',
  rubro: 'Barbería',
  descripcion: 'Cortes clásicos y modernos.',
  direccionLocal: 'Calle Gorriti 4520, Palermo, CABA, Argentina',
  telefono: '+54 11 4777-0000',
  email: null,
};
const SERVICIO_ID = '40000000-0000-0000-0000-000000000010';
const TURNO_ID = '60000000-0000-0000-0000-000000000200';

function turno(parcial: Partial<Turno> = {}): Turno {
  return {
    id: TURNO_ID,
    codigoReserva: 'TRN-ABC234',
    negocioId: NEGOCIO.id,
    negocioNombre: NEGOCIO.nombre,
    servicioId: SERVICIO_ID,
    servicioNombre: 'Corte Clásico + Barba',
    empleadoId: 'e1',
    empleadoNombre: 'Lucas Sosa',
    clienteId: 'c1',
    clienteNombre: 'Juan Ignacio Pérez',
    fecha: '2099-12-14',
    horaInicio: '11:00:00',
    horaFin: '11:50:00',
    lugar: NEGOCIO.direccionLocal,
    estado: 'CONFIRMADO',
    montoArs: 15000,
    metodoPago: 'MERCADO_PAGO',
    comprobanteUrl: null,
    bloqueoExpiraEn: null,
    motivoCancelacion: null,
    canceladoPor: null,
    reembolsado: false,
    esperandoDecisionCliente: false,
    reprogramable: true,
    cancelable: true,
    createdAt: new Date().toISOString(),
    ...parcial,
  };
}

const PENDIENTE = () => turno({ estado: 'PENDIENTE_PAGO', metodoPago: null, bloqueoExpiraEn: new Date(Date.now() + 10 * 60_000).toISOString() });

afterEach(() => {
  vi.restoreAllMocks();
  sessionStore.cerrar();
});

describe('Accesibilidad (axe) — acceso', () => {
  it('login con selector rápido de rol demo, dentro del layout (skip link, nav, main, footer)', async () => {
    renderConProveedores(
      <Routes>
        <Route element={<AppLayout />}>
          <Route path="/login" element={<LoginPage />} />
        </Route>
      </Routes>,
      { ruta: '/login', sinMain: true },
    );
    expect(screen.getByRole('button', { name: /entrar como owner/i })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /entrar como cliente/i })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /saltar al contenido/i })).toHaveAttribute('href', '#contenido');
    await expectSinViolaciones();
  });

  it('registro de cliente con consentimiento Ley 25.326 y errores de validación visibles', async () => {
    renderConProveedores(<RegistroClientePage />);
    await expectSinViolaciones();
    await userEvent.click(screen.getByRole('button', { name: /crear cuenta/i }));
    await expectSinViolaciones();
  });
});

describe('Accesibilidad (axe) — portal público', () => {
  it('listado de negocios', async () => {
    stubGet({ '/publico/negocios': [NEGOCIO] });
    renderConProveedores(<NegociosPage />);
    await screen.findByText(NEGOCIO.nombre);
    await expectSinViolaciones();
  });

  it('reserva: servicio → prestador → día → horario elegidos', async () => {
    iniciarSesionComo('CLIENTE');
    const hoy = hoyArgentina();
    const base = `/publico/negocios/${NEGOCIO.id}`;
    const disponibilidad: Disponibilidad = {
      negocioId: NEGOCIO.id,
      servicioId: SERVICIO_ID,
      servicioNombre: 'Corte Clásico + Barba',
      fecha: hoy,
      slots: [
        { empleadoId: 'e1', empleadoNombre: 'Lucas Sosa', horaInicio: '11:00:00', horaFin: '11:50:00', duracionMinutos: 50 },
        { empleadoId: 'e2', empleadoNombre: 'Diego Pereyra', horaInicio: '11:00:00', horaFin: '11:50:00', duracionMinutos: 50 },
        { empleadoId: 'e1', empleadoNombre: 'Lucas Sosa', horaInicio: '12:00:00', horaFin: '12:50:00', duracionMinutos: 50 },
      ],
    };
    stubGet({
      [base]: NEGOCIO,
      [`${base}/servicios`]: [{ id: SERVICIO_ID, nombre: 'Corte Clásico + Barba', descripcion: null, especializacion: null, montoArs: 15000, duracionMinutos: 50 }],
      [`${base}/servicios/${SERVICIO_ID}/empleados`]: [
        { id: 'e1', nombreCompleto: 'Lucas Sosa', especializacion: 'Barbería clásica' },
        { id: 'e2', nombreCompleto: 'Diego Pereyra', especializacion: null },
      ],
      [`${base}/servicios/${SERVICIO_ID}/disponibilidad`]: disponibilidad,
    });
    renderConProveedores(
      <Routes>
        <Route path="/negocios/:negocioId" element={<ReservarPage />} />
      </Routes>,
      { ruta: `/negocios/${NEGOCIO.id}?servicio=${SERVICIO_ID}&fecha=${hoy}&hora=11:00:00` },
    );
    await screen.findByRole('radio', { name: /2 disponibles/i });
    // Label in Name (WCAG 2.5.3): el nombre accesible del día empieza con el texto visible.
    expect(screen.getByRole('radio', { name: /^Hoy, / })).toHaveAttribute('aria-checked', 'true');
    expect(screen.getByRole('button', { name: /reservar y pagar/i })).toBeEnabled();
    await expectSinViolaciones();
  });
});

describe('Accesibilidad (axe) — checkout simulado', () => {
  function renderCheckout(datos: DatosTransferencia | null = null, turnoActual: () => Turno = PENDIENTE) {
    iniciarSesionComo('CLIENTE');
    stubGet({
      [`/clientes/me/turnos/${TURNO_ID}`]: () => turnoActual(),
      [`/pagos/transferencia/datos/${TURNO_ID}`]: datos,
    });
    return renderConProveedores(
      <Routes>
        <Route path="/checkout/:turnoId" element={<CheckoutPage />} />
      </Routes>,
      { ruta: `/checkout/${TURNO_ID}` },
    );
  }

  it('Mercado Pago: tabs vinculadas a su panel, contador como timer y aviso para lectores', async () => {
    renderCheckout();
    const tab = await screen.findByRole('tab', { name: /mercado pago/i });
    const panel = screen.getByRole('tabpanel', { name: /mercado pago/i });
    expect(tab).toHaveAttribute('aria-controls', panel.id);
    expect(screen.getByRole('timer')).toBeInTheDocument();
    expect(screen.getByTestId('aviso-tiempo')).toHaveAttribute('aria-live', 'assertive');
    await expectSinViolaciones();
  });

  it('transferencia: datos bancarios con botones de copiar y carga de comprobante', async () => {
    renderCheckout({
      turnoId: TURNO_ID,
      codigoReserva: 'TRN-ABC234',
      negocioNombre: NEGOCIO.nombre,
      cbu: '0000003100045892104412',
      cbuAlias: 'BARBERIA.NORTE.MP',
      montoArs: 15000,
      bloqueoExpiraEn: new Date(Date.now() + 10 * 60_000).toISOString(),
    });
    await userEvent.click(await screen.findByRole('tab', { name: /transferencia/i }));
    await screen.findByText('0000003100045892104412');
    expect(screen.getByRole('tabpanel', { name: /transferencia/i })).toBeInTheDocument();
    expect(screen.getByLabelText(/comprobante/i)).toBeInTheDocument();
    await expectSinViolaciones();
  });

  it('pago aprobado: el foco pasa al título de confirmación', async () => {
    let pagado = false;
    renderCheckout(null, () => (pagado ? turno({ estado: 'CONFIRMADO' }) : PENDIENTE()));
    vi.spyOn(api, 'post').mockImplementation(async () => {
      pagado = true;
      return { data: { turno: turno({ estado: 'CONFIRMADO' }), resultado: 'APROBADO', mensaje: 'Pago aprobado.' } };
    });
    await userEvent.click(await screen.findByRole('button', { name: /aprobar pago/i }));
    const titulo = await screen.findByRole('heading', { name: /tu turno está confirmado/i });
    await waitFor(() => expect(titulo).toHaveFocus());
    await expectSinViolaciones();
  });
});

describe('Accesibilidad (axe) — cliente', () => {
  it('mis turnos (confirmado, pendiente de pago y cancelado por emergencia)', async () => {
    iniciarSesionComo('CLIENTE');
    stubGet({
      '/clientes/me/turnos': [
        turno(),
        { ...PENDIENTE(), id: '60000000-0000-0000-0000-000000000201', codigoReserva: 'TRN-PEND01' },
        turno({ id: '60000000-0000-0000-0000-000000000202', codigoReserva: 'TRN-EMERG1', canceladoPor: 'EMPLEADO', motivoCancelacion: 'Corte de luz', esperandoDecisionCliente: true }),
      ],
    });
    renderConProveedores(<MisTurnosPage />);
    await screen.findByText('Requieren tu decisión');
    await expectSinViolaciones();
  });

  describe('privacidad / derechos ARCO', () => {
    const exportacion: ExportacionDatos = {
      generadoEn: '2026-12-11T12:00:00-03:00',
      marcoLegal: 'Ley 25.326',
      titular: {
        id: 'c1',
        nombreCompleto: 'Juan Ignacio Pérez',
        email: 'juan.perez@gmail.com',
        telefono: '+54 11 5555-1234',
        dni: null,
        aceptoLey25326: true,
        fechaConsentimiento: '2026-01-10T10:00:00-03:00',
        fechaAlta: '2026-01-10T10:00:00-03:00',
      },
      negociosVinculados: [{ negocioId: NEGOCIO.id, negocioNombre: NEGOCIO.nombre, primerTurnoAt: '2026-02-01T10:00:00-03:00', notasInternas: null }],
      turnos: [],
      notificaciones: [],
      aclaraciones: ['Los montos se conservan disociados.'],
    };

    function renderPrivacidad() {
      iniciarSesionComo('CLIENTE');
      stubGet({ '/clientes/me/privacidad/exportar': exportacion });
      renderConProveedores(<PrivacidadPage />);
    }

    it('acceso, rectificación y supresión', async () => {
      renderPrivacidad();
      await screen.findByRole('heading', { name: /acceso a tus datos/i });
      await expectSinViolaciones();
    });

    it('modal de supresión: sin violaciones y el foco no salta mientras se tipea la contraseña', async () => {
      renderPrivacidad();
      await userEvent.click(await screen.findByRole('button', { name: /solicitar supresión/i }));
      const dialogo = screen.getByRole('dialog', { name: /suprimir mis datos/i });
      await expectSinViolaciones();

      const password = within(dialogo).getByLabelText(/contraseña actual/i);
      await userEvent.click(password);
      await userEvent.keyboard('Clave123!');
      // Antes del arreglo del Modal, cada tecla re-ejecutaba el efecto de foco y mandaba el
      // foco al checkbox: la contraseña quedaba con un solo carácter.
      expect(password).toHaveValue('Clave123!');
      expect(password).toHaveFocus();
    });
  });
});

describe('Accesibilidad (axe) — bandeja de emails simulados', () => {
  const email: Notificacion = {
    id: '70000000-0000-0000-0000-000000000001',
    negocioId: NEGOCIO.id,
    negocioNombre: NEGOCIO.nombre,
    turnoId: TURNO_ID,
    codigoReserva: 'TRN-ABC234',
    destinatarioEmail: 'juan.perez@gmail.com',
    tipoEvento: 'CANCELACION_EMPLEADO',
    asunto: 'Tu turno fue cancelado por un imprevisto',
    cuerpoHtml: '<h1>Hola Juan</h1><p>El prestador tuvo un imprevisto.</p>',
    acciones: [
      { tipo: 'REPROGRAMAR_SIN_CARGO', etiqueta: 'Reprogramar sin cargo', turnoId: TURNO_ID, ruta: `/mis-turnos/${TURNO_ID}/reprogramar`, metodoHttp: null, endpoint: null, advertencia: null },
      {
        tipo: 'CANCELAR_CON_REEMBOLSO',
        etiqueta: 'Cancelar y recibir reembolso del 100%',
        turnoId: TURNO_ID,
        ruta: `/mis-turnos/${TURNO_ID}/cancelar-con-reembolso`,
        metodoHttp: null,
        endpoint: null,
        advertencia: null,
      },
    ],
    enviadoAt: '2026-12-11T09:00:00-03:00',
  };
  const pagina = (contenido: Notificacion[]): Pagina<Notificacion> => ({ contenido, pagina: 0, tamanio: 20, totalElementos: contenido.length, totalPaginas: 1 });

  it('cliente: lista, detalle con iframe sandbox titulado y botones del email', async () => {
    iniciarSesionComo('CLIENTE');
    stubGet({ '/notificaciones-simuladas': pagina([email]) });
    renderConProveedores(<BandejaPage />);
    const iframe = await screen.findByTitle(`Contenido del email: ${email.asunto}`);
    expect(iframe).toHaveAttribute('sandbox', '');
    expect(screen.getByRole('button', { name: 'Reprogramar sin cargo' })).toBeEnabled();
    await expectSinViolaciones();
  });

  it('admin: botón "Simular disparo recordatorio 48 hs" con región de estado preexistente', async () => {
    iniciarSesionComo('ADMIN');
    stubGet({ '/notificaciones-simuladas': pagina([email]) });
    renderConProveedores(<BandejaPage />);
    await screen.findByRole('button', { name: /simular disparo recordatorio 48 hs/i });
    expect(screen.getAllByRole('status').length).toBeGreaterThan(0);
    await expectSinViolaciones();
  });

  it('bandeja vacía', async () => {
    iniciarSesionComo('CLIENTE');
    stubGet({ '/notificaciones-simuladas': pagina([]) });
    renderConProveedores(<BandejaPage />);
    await screen.findByText('No hay emails en la bandeja.');
    await expectSinViolaciones();
  });
});
