import { CalendarPlus, CheckCircle2, CreditCard, FileUp, Landmark, Mail, PartyPopper, XCircle } from 'lucide-react';
import { useCallback, useEffect, useRef, useState, type FormEvent } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { useCancelarCheckout, useComprobanteTransferencia, useDatosTransferencia, useMiTurno, usePagoMercadoPago } from '../../api/cliente';
import { CODIGO_BLOQUEO_EXPIRADO, CODIGO_TRANSFERENCIA_NO_DISPONIBLE, aApiError } from '../../api/errors';
import type { PagoResponse, Turno } from '../../api/types';
import { Alert } from '../../components/ui/Alert';
import { Button } from '../../components/ui/Button';
import { clasesBoton } from '../../components/ui/clases';
import { Card, PageHeader } from '../../components/ui/Card';
import { CuentaRegresiva } from '../../components/ui/CuentaRegresiva';
import { ModalConfirmacion } from '../../components/ui/ModalConfirmacion';
import { PASOS_RESERVA } from '../../components/ui/pasos';
import { Stepper } from '../../components/ui/Stepper';
import { Cargando, ErrorAlert } from '../../components/ui/Estados';
import { DatosTransferenciaPanel } from './DatosTransferenciaPanel';
import { ResumenTurno } from '../cliente/ResumenTurno';
import { formatARS } from '../../lib/format';
import { desfaseDe } from '../../lib/reglas';
import { rutaSelectorDe } from '../../lib/rutas';
import { useNavegacionRoving } from '../../lib/useNavegacionRoving';

const AVISO_EXPIRADO =
  'Pasaron los 10 minutos para completar el pago y el horario se liberó. Elegí un horario nuevo para volver a reservar.';

const AVISO_CANCELADA = 'El horario quedó libre y no se te cobró nada. Si querés, elegí otro día u horario.';

const EXTENSIONES = /\.(pdf|jpe?g|png)$/i;

const SOLO_MERCADO_PAGO = 'Este negocio solo acepta Mercado Pago';

const MEDIOS = ['MP', 'TRANSFERENCIA'] as const;
type Medio = (typeof MEDIOS)[number];

export function CheckoutPage() {
  const { turnoId } = useParams();
  const navigate = useNavigate();
  const turno = useMiTurno(turnoId, { refetchInterval: 15_000 });
  const mp = usePagoMercadoPago();
  const transferencia = useComprobanteTransferencia();
  const cancelar = useCancelarCheckout(turnoId ?? '');
  const [confirmandoCancelacion, setConfirmandoCancelacion] = useState(false);
  const [medio, setMedio] = useState<Medio>('MP');
  const [archivo, setArchivo] = useState<File | null>(null);
  const [errorArchivo, setErrorArchivo] = useState<string>();
  const [ultimoPago, setUltimoPago] = useState<PagoResponse | null>(null);
  // El 409 del POST del comprobante es definitivo aunque después se resetee la mutación.
  const [comprobanteRechazadoPorNegocio, setComprobanteRechazadoPorNegocio] = useState(false);

  const datos = turno.data;
  // Los datos bancarios se piden recién al elegir transferencia (minimización, Ley 25.326).
  const datosTransferencia = useDatosTransferencia(turnoId, medio === 'TRANSFERENCIA' && datos?.estado === 'PENDIENTE_PAGO');
  const volverAlSelector = useCallback(() => {
    if (!datos) return;
    navigate(rutaSelectorDe(datos), { replace: true, state: { aviso: AVISO_EXPIRADO } });
  }, [datos, navigate]);

  // 409: el negocio no informó CBU ni alias (lo dice el GET de datos o el POST del comprobante).
  const sinTransferencia =
    comprobanteRechazadoPorNegocio ||
    esCodigo(datosTransferencia.error, CODIGO_TRANSFERENCIA_NO_DISPONIBLE) ||
    esCodigo(mp.error ?? transferencia.error, CODIGO_TRANSFERENCIA_NO_DISPONIBLE);
  const medioActivo: Medio = sinTransferencia ? 'MP' : medio;
  // Pestañas según ARIA APG: un solo tab stop, flechas izquierda/derecha (con vuelta), Home/End
  // y activación automática. "Transferencia" se saltea cuando el negocio no la acepta.
  const rovingMedios = useNavegacionRoving({
    opciones: MEDIOS,
    seleccionado: MEDIOS.indexOf(medioActivo),
    deshabilitada: (m) => m === 'TRANSFERENCIA' && sinTransferencia,
    onSeleccionar: setMedio,
    orientacion: 'horizontal',
  });
  // Si la pestaña con foco pasa a deshabilitada (409), el foco no se pierde: va a Mercado Pago.
  useEffect(() => {
    if (sinTransferencia && document.activeElement === document.getElementById('tab-transferencia')) {
      document.getElementById('tab-mp')?.focus();
    }
  }, [sinTransferencia]);

  if (turno.isPending) return <Cargando />;
  if (turno.error || !datos) return <ErrorAlert error={turno.error} titulo="No encontramos esta reserva" reintentar={() => void turno.refetch()} />;

  const errorPago = aApiErrorSiHay(mp.error ?? transferencia.error);
  const errorDatosTransferencia = aApiErrorSiHay(datosTransferencia.error);
  if (errorPago?.codigo === CODIGO_BLOQUEO_EXPIRADO || errorDatosTransferencia?.codigo === CODIGO_BLOQUEO_EXPIRADO) {
    return <Expirado turno={datos} />;
  }

  if (datos.estado === 'CONFIRMADO') {
    return <Confirmado turno={datos} pago={ultimoPago} />;
  }
  if (datos.estado !== 'PENDIENTE_PAGO') {
    return datos.canceladoPor === 'SISTEMA_EXPIRACION' ? (
      <Expirado turno={datos} />
    ) : (
      <Card className="mx-auto max-w-xl space-y-3">
        <Alert tipo="info" titulo="Esta reserva ya no está pendiente de pago" />
        <Link to={`/mis-turnos/${datos.id}`} className={clasesBoton('secundario')}>
          Ver el turno
        </Link>
      </Card>
    );
  }

  const pagando = mp.isPending || transferencia.isPending || cancelar.isPending;

  // "Cancelar reserva": libera el horario al instante. Salir de la pantalla sin cancelar deja
  // el horario reservado hasta que termine el contador.
  const cancelarReserva = () => {
    cancelar.mutate(undefined, {
      onSuccess: (cancelado) =>
        navigate(rutaSelectorDe(cancelado), {
          replace: true,
          state: { aviso: AVISO_CANCELADA, tituloAviso: 'Cancelaste la reserva', tipoAviso: 'info' },
        }),
    });
  };

  const pagarMp = (resultado: 'APROBADO' | 'RECHAZADO') => {
    transferencia.reset();
    mp.mutate({ turnoId: datos.id, resultado }, { onSuccess: setUltimoPago });
  };

  const enviarComprobante = (e: FormEvent) => {
    e.preventDefault();
    if (!archivo) {
      setErrorArchivo('Adjuntá el comprobante de la transferencia.');
      return;
    }
    if (!EXTENSIONES.test(archivo.name)) {
      setErrorArchivo('El comprobante debe ser un archivo .pdf, .jpg, .jpeg o .png.');
      return;
    }
    setErrorArchivo(undefined);
    mp.reset();
    transferencia.mutate(
      { turnoId: datos.id, archivo },
      {
        onSuccess: setUltimoPago,
        onError: (e) => {
          if (aApiError(e).codigo === CODIGO_TRANSFERENCIA_NO_DISPONIBLE) setComprobanteRechazadoPorNegocio(true);
        },
      },
    );
  };

  return (
    <div className="mx-auto max-w-5xl space-y-6">
      <Stepper pasos={PASOS_RESERVA} actual={4} />
      <PageHeader
        titulo="Pagá tu reserva"
        descripcion={
          <>
            Elegí cómo pagar y completá el pago antes de que termine el contador. Reserva <strong className="font-mono">{datos.codigoReserva}</strong> · pago simulado (MVP educativo).
          </>
        }
      />
      <div className="grid gap-6 md:grid-cols-[minmax(0,1fr)_20rem] lg:grid-cols-[minmax(0,1fr)_22rem]">
        <div className="min-w-0 space-y-5">
          <CuentaRegresiva bloqueoExpiraEn={datos.bloqueoExpiraEn} desfaseMs={desfaseDe(datos.id)} onExpirar={volverAlSelector} />
          <Card>
            <h2 className="text-2xl font-bold">Elegí cómo pagar</h2>
            <div className="mt-4 grid grid-cols-2 gap-3" role="tablist" aria-label="Medio de pago" aria-orientation="horizontal">
              <button
                type="button"
                role="tab"
                id="tab-mp"
                aria-selected={medioActivo === 'MP'}
                aria-controls={medioActivo === 'MP' ? 'panel-medio-pago' : undefined}
                {...rovingMedios.propsOpcion(0)}
                onClick={() => setMedio('MP')}
                className={`flex min-h-14 min-w-0 items-center justify-center gap-2 rounded-control border-2 px-2 py-2 text-sm font-semibold break-words transition-colors sm:px-3 sm:text-md ${medioActivo === 'MP' ? 'border-primary bg-primary text-white' : 'border-borde bg-white hover:border-primary/50'}`}
              >
                <CreditCard className="size-5 shrink-0" aria-hidden /> Mercado Pago
              </button>
              <button
                type="button"
                role="tab"
                id="tab-transferencia"
                aria-selected={medioActivo === 'TRANSFERENCIA'}
                aria-controls={medioActivo === 'TRANSFERENCIA' ? 'panel-medio-pago' : undefined}
                aria-describedby={sinTransferencia ? 'solo-mercado-pago' : undefined}
                disabled={sinTransferencia}
                {...rovingMedios.propsOpcion(1)}
                onClick={() => setMedio('TRANSFERENCIA')}
                className={`flex min-h-14 min-w-0 items-center justify-center gap-2 rounded-control border-2 px-2 py-2 text-sm font-semibold break-words transition-colors sm:px-3 sm:text-md disabled:cursor-not-allowed disabled:opacity-50 ${medioActivo === 'TRANSFERENCIA' ? 'border-primary bg-primary text-white' : 'border-borde bg-white hover:border-primary/50'}`}
              >
                <Landmark className="size-5 shrink-0" aria-hidden /> Transferencia
              </button>
            </div>
            {sinTransferencia && (
              <p id="solo-mercado-pago" role="status" className="mt-4 rounded-control border border-warning/50 bg-warning-suave px-4 py-3 text-md font-medium text-primary">
                {SOLO_MERCADO_PAGO}. Podés pagar con Mercado Pago mientras siga corriendo el contador.
              </p>
            )}

            {medioActivo === 'MP' ? (
              <div className="mt-5 space-y-4" role="tabpanel" id="panel-medio-pago" aria-labelledby="tab-mp">
                <p className="text-md text-primary/80">Simulá la respuesta de la pasarela de Mercado Pago. Si el pago se rechaza podés reintentar mientras el contador siga corriendo.</p>
                <div className="flex flex-col gap-3 sm:flex-row sm:flex-wrap">
                  <Button variante="acento" tamanio="lg" onClick={() => pagarMp('APROBADO')} disabled={pagando} cargando={mp.isPending && mp.variables?.resultado === 'APROBADO'} icono={<CheckCircle2 className="size-5" aria-hidden />}>
                    Aprobar pago
                  </Button>
                  <Button variante="peligro-borde" tamanio="lg" onClick={() => pagarMp('RECHAZADO')} disabled={pagando} cargando={mp.isPending && mp.variables?.resultado === 'RECHAZADO'} icono={<XCircle className="size-5" aria-hidden />}>
                    Simular rechazo
                  </Button>
                </div>
              </div>
            ) : (
              // role="tabpanel" no está permitido sobre <form>: el panel lo envuelve.
              <div className="mt-5" role="tabpanel" id="panel-medio-pago" aria-labelledby="tab-transferencia">
                <form className="space-y-4" onSubmit={enviarComprobante} noValidate>
                  <p className="text-md text-primary/80">
                    Transferí <strong>{formatARS(datos.montoArs)}</strong> a la cuenta del negocio y adjuntá el comprobante antes de que termine el contador. Al recibirlo, el turno queda confirmado.
                  </p>
                  {datosTransferencia.isPending ? (
                    <Cargando texto="Cargando los datos bancarios del negocio…" />
                  ) : datosTransferencia.data ? (
                    <DatosTransferenciaPanel datos={datosTransferencia.data} />
                  ) : (
                    <ErrorAlert error={datosTransferencia.error} titulo="No pudimos cargar los datos bancarios" reintentar={() => void datosTransferencia.refetch()} />
                  )}
                  <p className="text-sm text-primary/75">Simulación MVP: del comprobante solo se guarda el nombre del archivo.</p>
                  <div>
                    <label htmlFor="comprobante" className="block text-md font-semibold">
                      Comprobante (.pdf, .jpg o .png)
                    </label>
                    <input
                      id="comprobante"
                      type="file"
                      accept=".pdf,.jpg,.jpeg,.png,application/pdf,image/jpeg,image/png"
                      onChange={(e) => setArchivo(e.target.files?.[0] ?? null)}
                      aria-invalid={errorArchivo ? true : undefined}
                      aria-describedby={errorArchivo ? 'comprobante-error' : undefined}
                      className="mt-2 block w-full rounded-control border border-dashed border-primary/50 bg-base p-3 text-sm file:mr-3 file:min-h-11 file:cursor-pointer file:rounded-control file:border-0 file:bg-primary file:px-4 file:py-2 file:font-semibold file:text-white"
                    />
                    {errorArchivo && (
                      <p id="comprobante-error" className="mt-2 text-sm font-semibold text-danger-strong">
                        {errorArchivo}
                      </p>
                    )}
                  </div>
                  <Button type="submit" variante="acento" tamanio="lg" disabled={pagando || !datosTransferencia.data} cargando={transferencia.isPending} icono={<FileUp className="size-5" aria-hidden />}>
                    Enviar comprobante
                  </Button>
                </form>
              </div>
            )}

            {ultimoPago?.resultado === 'RECHAZADO' && (
              <Alert tipo="peligro" titulo="El pago fue rechazado" className="mt-4">
                {ultimoPago.mensaje}
              </Alert>
            )}
            {errorPago && errorPago.codigo !== CODIGO_TRANSFERENCIA_NO_DISPONIBLE && <ErrorAlert error={errorPago} className="mt-4" />}
          </Card>
          <Card className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
            <div>
              <h2 className="text-xl font-bold">¿No vas a continuar?</h2>
              <p className="mt-1 text-md text-primary/80">
                Cancelá la reserva y el horario queda libre al instante. Si solo salís de esta pantalla, el horario sigue reservado hasta que termine el contador.
              </p>
            </div>
            <Button
              variante="peligro-borde"
              className="shrink-0"
              onClick={() => {
                cancelar.reset();
                setConfirmandoCancelacion(true);
              }}
              disabled={pagando}
              icono={<XCircle className="size-5" aria-hidden />}
            >
              Cancelar reserva
            </Button>
          </Card>
        </div>
        <ResumenTurno turno={datos} />
      </div>
      <ModalConfirmacion
        abierto={confirmandoCancelacion}
        titulo="¿Cancelar esta reserva?"
        textoConfirmar="Sí, cancelar reserva"
        textoCerrar="No, seguir con el pago"
        onConfirmar={cancelarReserva}
        onCerrar={() => setConfirmandoCancelacion(false)}
        cargando={cancelar.isPending}
        error={cancelar.error}
      >
        <p>El horario se libera ahora mismo y otra persona lo puede reservar.</p>
        <p>No se te cobra nada porque todavía no pagaste.</p>
      </ModalConfirmacion>
    </div>
  );
}

function aApiErrorSiHay(e: unknown) {
  return e ? aApiError(e) : null;
}

function esCodigo(e: unknown, codigo: string): boolean {
  return aApiErrorSiHay(e)?.codigo === codigo;
}

function Expirado({ turno }: { turno: Turno }) {
  // El aviso recibe el foco al aparecer: el lector lo anuncia y el siguiente Tab es el link.
  const aviso = useRef<HTMLDivElement>(null);
  useEffect(() => {
    aviso.current?.focus();
  }, []);
  return (
    <Card className="mx-auto max-w-xl space-y-4 text-center">
      <div ref={aviso} tabIndex={-1} className="rounded-control text-left focus:outline-none focus-visible:ring-4 focus-visible:ring-secondary-strong">
        <Alert tipo="advertencia" titulo="Se venció el tiempo para pagar">
          {AVISO_EXPIRADO}
        </Alert>
      </div>
      <Link to={rutaSelectorDe(turno)} className={`${clasesBoton('acento', 'lg')} w-full sm:w-auto`}>
        <CalendarPlus className="size-5" aria-hidden />
        Elegir un horario nuevo en {turno.negocioNombre}
      </Link>
    </Card>
  );
}

function Confirmado({ turno, pago }: { turno: Turno; pago: PagoResponse | null }) {
  // Los botones de pago desaparecen al confirmarse: el foco pasa al título para que el lector
  // de pantalla anuncie el resultado en lugar de quedar en el <body>.
  const titulo = useRef<HTMLHeadingElement>(null);
  useEffect(() => {
    titulo.current?.focus();
  }, []);
  return (
    <div className="mx-auto max-w-3xl space-y-4">
      <Card className="relative isolate overflow-hidden border-t-4 border-t-accent text-center">
        <div aria-hidden className="blob-marca absolute -right-20 -top-24 -z-10 size-64 bg-accent/20" />
        <div aria-hidden className="mx-auto flex size-20 items-center justify-center rounded-full bg-linear-to-br from-accent/30 to-secondary/20">
          <CheckCircle2 className="size-11 text-accent-strong" strokeWidth={2.25} />
        </div>
        <h1 ref={titulo} tabIndex={-1} className="mt-4 text-3xl font-bold tracking-tight focus:outline-none md:text-4xl">
          ¡Tu turno está confirmado!
        </h1>
        <p className="mt-2 text-md text-primary/75">{pago?.mensaje ?? 'Recibimos tu pago.'}</p>
        <p className="mt-3 inline-flex flex-wrap items-center justify-center gap-x-2 gap-y-1 text-md">
          <Mail className="size-5 text-secondary-strong" aria-hidden />
          Te enviamos el email de confirmación.
          <Link to="/bandeja" className="font-semibold text-secondary-strong underline underline-offset-2">
            Ver bandeja de emails
          </Link>
        </p>
        <p className="mt-3 inline-flex items-center gap-2 text-sm font-semibold text-accent-strong">
          <PartyPopper className="size-5" aria-hidden /> Te esperamos en el local el día del turno.
        </p>
      </Card>
      <ResumenTurno turno={turno} />
      <div className="flex flex-col gap-3 sm:flex-row sm:justify-center">
        <Link to="/mis-turnos" className={clasesBoton('acento', 'lg')}>
          Ir a Mis turnos
        </Link>
        <Link to="/" className={clasesBoton('secundario', 'lg')}>
          Reservar otro turno
        </Link>
      </div>
    </div>
  );
}
