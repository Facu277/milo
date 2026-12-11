import { ArrowLeft, CalendarCheck, Check, Clock, LogIn, MapPin, Phone } from 'lucide-react';
import { useEffect, useRef, useState } from 'react';
import { Link, useLocation, useNavigate, useParams, useSearchParams } from 'react-router-dom';
import { useReservar } from '../../api/cliente';
import { aApiError, CODIGO_LIMITE_PENDIENTES } from '../../api/errors';
import { useNegocioPublico, usePrestadores, useServiciosPublicos } from '../../api/publico';
import { useAuth } from '../../auth/useAuth';
import { Alert } from '../../components/ui/Alert';
import { Button } from '../../components/ui/Button';
import { clasesBoton } from '../../components/ui/clases';
import { Card } from '../../components/ui/Card';
import { Cargando, ErrorAlert, Vacio } from '../../components/ui/Estados';
import { PASOS_RESERVA } from '../../components/ui/pasos';
import { Stepper } from '../../components/ui/Stepper';
import { formatARS, formatFechaLarga, formatHora, hoyArgentina, capitalizar } from '../../lib/format';
import { useNavegacionRoving } from '../../lib/useNavegacionRoving';
import { NumeroPaso, SelectorHorario } from './SelectorHorario';
import { CUALQUIERA, claveSlot } from './slots';

/**
 * Portal público: negocio → servicio → prestador (o cualquiera) → día → horario libre real →
 * checkout. La selección vive en la URL (?servicio&empleado&fecha&hora), así sobrevive al
 * paso por el login.
 */
export function ReservarPage() {
  const { negocioId } = useParams();
  const [params, setParams] = useSearchParams();
  const navigate = useNavigate();
  const location = useLocation();
  const { usuario } = useAuth();
  const negocio = useNegocioPublico(negocioId);
  const servicios = useServiciosPublicos(negocioId);
  const reservar = useReservar();
  const estadoNavegacion = location.state as { aviso?: string; tituloAviso?: string; tipoAviso?: 'advertencia' | 'info' } | null;
  const aviso = estadoNavegacion?.aviso;

  const servicioId = params.get('servicio');
  const empleadoId = params.get('empleado') ?? CUALQUIERA;
  const fecha = params.get('fecha') ?? '';
  const hora = params.get('hora');
  const prestadores = usePrestadores(negocioId, servicioId);
  const servicio = servicios.data?.find((s) => s.id === servicioId);
  const prestador = prestadores.data?.find((p) => p.id === empleadoId);
  const resumenRef = useRef<HTMLDivElement>(null);
  const avisoRef = useRef<HTMLDivElement>(null);
  const hayAviso = Boolean(aviso) && !negocio.isPending;
  // Solo para el indicador de pasos: "Cualquiera disponible" viene marcado por defecto, así que
  // el paso Prestador se da por hecho cuando se toca prestador, día u horario.
  const [prestadorElegido, setPrestadorElegido] = useState(() => params.has('empleado') || params.has('hora'));
  // Checkout vencido: el foco va al aviso para que el lector lo lea y el teclado arranque ahí.
  useEffect(() => {
    if (hayAviso) avisoRef.current?.focus();
  }, [hayAviso]);

  const actualizar = (cambios: Record<string, string | null>) => {
    const nuevo = new URLSearchParams(params);
    Object.entries(cambios).forEach(([k, v]) => (v === null ? nuevo.delete(k) : nuevo.set(k, v)));
    setParams(nuevo, { replace: true });
    reservar.reset();
  };

  const listaServicios = servicios.data ?? [];
  const elegirServicio = (id: string) => {
    setPrestadorElegido(false);
    actualizar({ servicio: id, empleado: null, hora: null, fecha: fecha || hoyArgentina() });
  };
  const rovingServicio = useNavegacionRoving({
    opciones: listaServicios,
    seleccionado: listaServicios.findIndex((s) => s.id === servicioId),
    onSeleccionar: (s) => elegirServicio(s.id),
  });

  // Al elegir horario con el mouse se acerca el resumen; con flechas no, para no alejar de la
  // vista la opción que tiene el foco mientras se recorre el grupo.
  const eleccionPorTeclado = useRef(false);
  useEffect(() => {
    if (hora && !eleccionPorTeclado.current) resumenRef.current?.scrollIntoView?.({ behavior: 'smooth', block: 'nearest' });
  }, [hora]);

  if (negocio.isPending) return <Cargando />;
  if (negocio.error || !negocio.data) {
    return (
      <div className="space-y-4">
        <ErrorAlert error={negocio.error} titulo="Este negocio no está disponible" />
        <Link to="/" className={clasesBoton('secundario')}>
          Ver otros negocios
        </Link>
      </div>
    );
  }
  const n = negocio.data;
  const errorReserva = reservar.error ? aApiError(reservar.error) : null;
  const puedeReservar = usuario?.rol === 'CLIENTE';
  const paso = !servicioId ? 1 : !prestadorElegido && !hora ? 2 : 3;

  const confirmar = () => {
    if (!servicioId || !fecha || !hora || !negocioId) return;
    reservar.mutate(
      { negocioId, servicioId, empleadoId: empleadoId || null, fecha, horaInicio: formatHora(hora) },
      { onSuccess: (turno) => navigate(`/checkout/${turno.id}`) },
    );
  };

  return (
    <div className="space-y-6">
      {aviso && (
        <div ref={avisoRef} tabIndex={-1} className="rounded-control focus:outline-none focus-visible:ring-4 focus-visible:ring-secondary-strong">
          <Alert tipo={estadoNavegacion?.tipoAviso ?? 'advertencia'} titulo={estadoNavegacion?.tituloAviso ?? 'Se venció el tiempo para pagar'}>
            {aviso}
          </Alert>
        </div>
      )}

      <header className="space-y-3">
        <Link to="/" className="inline-flex min-h-11 items-center gap-2 rounded-control text-md font-semibold text-secondary-strong hover:underline">
          <ArrowLeft className="size-5" aria-hidden /> Ver otros negocios
        </Link>
        <div>
          <p className="text-sm font-semibold text-accent-strong">{n.rubro}</p>
          <h1 className="text-3xl font-bold tracking-tight md:text-4xl">{n.nombre}</h1>
          <p className="mt-2 max-w-[70ch] text-md text-primary/75">Seguí los pasos: elegí el servicio, quién te atiende y el horario. Al final pagás online para confirmar.</p>
          {n.descripcion && <p className="mt-2 max-w-[70ch] text-md">{n.descripcion}</p>}
        </div>
        <div className="flex flex-wrap gap-x-6 gap-y-2 text-md">
          <p className="flex items-start gap-2">
            <MapPin className="mt-1 size-5 shrink-0 text-secondary-strong" aria-hidden />
            <span>
              <strong>Atención presencial en el local:</strong> {n.direccionLocal}
            </span>
          </p>
          {n.telefono && (
            <p className="flex items-center gap-2">
              <Phone className="size-5 text-secondary-strong" aria-hidden />
              {n.telefono}
            </p>
          )}
        </div>
      </header>

      <Stepper pasos={PASOS_RESERVA} actual={paso} />

      <div className="grid gap-6 lg:grid-cols-[minmax(0,1fr)_22rem]">
        <div className="min-w-0 space-y-6">
          <Card>
            <h2 className="mb-1 flex items-center gap-3 text-2xl font-bold">
              <NumeroPaso n={1} hecho={Boolean(servicioId)} /> Elegí el servicio
            </h2>
            <p className="mb-4 text-md text-primary/75">Tocá una opción. Ves el precio y cuánto dura.</p>
            {servicios.isPending ? (
              <Cargando />
            ) : servicios.error ? (
              <ErrorAlert error={servicios.error} reintentar={() => void servicios.refetch()} />
            ) : servicios.data.length === 0 ? (
              <Vacio titulo="Este negocio todavía no publicó servicios.">Probá con otro negocio del portal.</Vacio>
            ) : (
              <div className="grid gap-3 sm:grid-cols-2" role="radiogroup" aria-label="Servicio">
                {servicios.data.map((s, i) => {
                  const activo = s.id === servicioId;
                  return (
                    <button
                      key={s.id}
                      type="button"
                      role="radio"
                      aria-checked={activo}
                      {...rovingServicio.propsOpcion(i)}
                      onClick={() => elegirServicio(s.id)}
                      className={`relative min-h-24 rounded-control border-2 p-4 text-left transition duration-200 ${
                        activo ? 'border-accent-strong bg-accent-suave shadow-card' : 'border-borde bg-white hover:border-accent hover:shadow-card'
                      }`}
                    >
                      <span className="flex items-start justify-between gap-3">
                        <span className="text-lg font-bold leading-snug">{s.nombre}</span>
                        <span className="shrink-0 text-lg font-bold">{formatARS(s.montoArs)}</span>
                      </span>
                      {s.especializacion && <span className="block text-sm text-primary/75">{s.especializacion}</span>}
                      {s.descripcion && <span className="mt-1 block text-sm text-primary/75">{s.descripcion}</span>}
                      <span className="mt-3 flex items-center justify-between gap-2">
                        <span className="inline-flex items-center gap-1.5 text-sm font-medium text-primary/75">
                          <Clock className="size-4" aria-hidden />
                          {s.duracionMinutos ? `${s.duracionMinutos} min` : 'Duración según el prestador'}
                        </span>
                        {activo && (
                          <span className="flex size-7 items-center justify-center rounded-full bg-accent text-primary" aria-hidden>
                            <Check className="size-4" strokeWidth={3} />
                          </span>
                        )}
                      </span>
                    </button>
                  );
                })}
              </div>
            )}
          </Card>

          {servicioId && negocioId && (
            <Card
              onKeyDownCapture={() => {
                eleccionPorTeclado.current = true;
              }}
              onPointerDownCapture={() => {
                eleccionPorTeclado.current = false;
              }}
            >
              <h2 className="mb-1 text-2xl font-bold">Prestador, día y horario</h2>
              <p className="mb-5 text-md text-primary/75">Elegí quién te atiende (o dejá “Cualquiera disponible”), después el día y un horario libre.</p>
              <SelectorHorario
                negocioId={negocioId}
                servicioId={servicioId}
                empleadoId={empleadoId}
                fecha={fecha}
                seleccion={hora ? claveSlot(empleadoId || null, hora) : null}
                pasoInicial={2}
                onEmpleado={(id) => {
                  setPrestadorElegido(true);
                  actualizar({ empleado: id || null, hora: null });
                }}
                onFecha={(f) => {
                  setPrestadorElegido(true);
                  actualizar({ fecha: f, hora: null });
                }}
                onSlot={(s) => {
                  setPrestadorElegido(true);
                  actualizar({ hora: s.horaInicio });
                }}
              />
            </Card>
          )}
        </div>

        <aside ref={resumenRef} aria-labelledby="titulo-resumen" className="min-w-0">
          <Card className="border-t-4 border-t-accent lg:sticky lg:top-[calc(var(--spacing-header)+1.5rem)]">
            <h2 id="titulo-resumen" className="text-2xl font-bold">
              Tu reserva
            </h2>
            <dl className="mt-4 space-y-3 text-md">
              <FilaResumen etiqueta="Servicio" valor={servicio?.nombre} />
              <FilaResumen etiqueta="Prestador" valor={empleadoId ? prestador?.nombreCompleto : 'Cualquiera disponible'} />
              <FilaResumen etiqueta="Día y hora" valor={fecha && hora ? `${capitalizar(formatFechaLarga(fecha))} · ${formatHora(hora)} hs` : undefined} />
              <FilaResumen etiqueta="Lugar" valor={n.direccionLocal} />
              <div className="border-t border-borde pt-3">
                <dt className="text-sm font-semibold text-primary/75">Total a pagar</dt>
                <dd className="text-3xl font-bold tracking-tight">{servicio ? formatARS(servicio.montoArs) : '—'}</dd>
              </div>
            </dl>
            <p className="mt-4 rounded-control bg-warning-suave p-3 text-sm text-primary">
              Al continuar, el horario queda reservado por <strong>10 minutos</strong> mientras pagás. Podés reprogramar sin costo hasta 48 hs antes; si cancelás, no se devuelve el dinero.
            </p>
            {errorReserva && (
              <div className="mt-4 space-y-3">
                <ErrorAlert error={errorReserva} titulo="No pudimos reservar" />
                {errorReserva.codigo === CODIGO_LIMITE_PENDIENTES && (
                  <Link to="/mis-turnos" className={`${clasesBoton('secundario', 'sm')} w-full`}>
                    Ver mis pagos pendientes
                  </Link>
                )}
              </div>
            )}
            <div className="mt-5">
              {!usuario ? (
                <Link to="/login" state={{ desde: `${location.pathname}${location.search}` }} className={`${clasesBoton('primario', 'lg')} w-full`}>
                  <LogIn className="size-5" aria-hidden />
                  Ingresá para reservar
                </Link>
              ) : puedeReservar ? (
                <>
                  <Button variante="acento" tamanio="lg" className="w-full" disabled={!servicioId || !fecha || !hora} cargando={reservar.isPending} onClick={confirmar} icono={<CalendarCheck className="size-5" aria-hidden />}>
                    Reservar y pagar
                  </Button>
                  {!hora && <p className="mt-2 text-center text-sm text-primary/75">Elegí un horario para continuar.</p>}
                </>
              ) : (
                <Alert tipo="info">Para reservar necesitás ingresar con una cuenta de cliente.</Alert>
              )}
            </div>
          </Card>
        </aside>
      </div>
    </div>
  );
}

function FilaResumen({ etiqueta, valor }: { etiqueta: string; valor: string | null | undefined }) {
  return (
    <div>
      <dt className="text-sm font-semibold text-primary/75">{etiqueta}</dt>
      <dd className={valor ? 'font-semibold' : 'text-primary/75'}>{valor ?? 'Sin elegir'}</dd>
    </div>
  );
}
