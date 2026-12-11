import { CalendarCheck, Clock, LogIn, MapPin, Phone } from 'lucide-react';
import { useEffect, useRef } from 'react';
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
import { formatARS, formatFechaLarga, formatHora, hoyArgentina, capitalizar } from '../../lib/format';
import { useNavegacionRoving } from '../../lib/useNavegacionRoving';
import { SelectorHorario } from './SelectorHorario';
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
  const aviso = (location.state as { aviso?: string } | null)?.aviso;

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
  const elegirServicio = (id: string) => actualizar({ servicio: id, empleado: null, hora: null, fecha: fecha || hoyArgentina() });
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
        <div ref={avisoRef} tabIndex={-1} className="rounded-lg focus:outline-none focus-visible:ring-2 focus-visible:ring-secondary-strong">
          <Alert tipo="advertencia" titulo="Se venció el tiempo para pagar">
            {aviso}
          </Alert>
        </div>
      )}
      <Card>
        <h1 className="text-2xl font-bold">{n.nombre}</h1>
        <p className="text-sm text-primary/70">{n.rubro}</p>
        {n.descripcion && <p className="mt-2 text-sm">{n.descripcion}</p>}
        <div className="mt-3 flex flex-wrap gap-x-6 gap-y-1 text-sm">
          <p className="flex items-center gap-1.5">
            <MapPin className="size-4 text-secondary-strong" aria-hidden />
            <span>
              <strong>Atención presencial en el local:</strong> {n.direccionLocal}
            </span>
          </p>
          {n.telefono && (
            <p className="flex items-center gap-1.5">
              <Phone className="size-4 text-secondary-strong" aria-hidden />
              {n.telefono}
            </p>
          )}
        </div>
      </Card>

      <div className="grid gap-6 lg:grid-cols-[1fr_22rem]">
        <div className="space-y-6">
          <Card>
            <h2 className="mb-3 text-lg font-semibold">1. Elegí el servicio</h2>
            {servicios.isPending ? (
              <Cargando />
            ) : servicios.error ? (
              <ErrorAlert error={servicios.error} reintentar={() => void servicios.refetch()} />
            ) : servicios.data.length === 0 ? (
              <Vacio titulo="Este negocio todavía no publicó servicios." />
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
                      className={`rounded-lg border p-3 text-left ${activo ? 'border-primary ring-2 ring-primary' : 'border-primary/20 hover:border-primary/50'}`}
                    >
                      <span className="flex items-start justify-between gap-2">
                        <span className="font-semibold">{s.nombre}</span>
                        <span className="shrink-0 font-bold">{formatARS(s.montoArs)}</span>
                      </span>
                      {s.especializacion && <span className="block text-xs text-primary/70">{s.especializacion}</span>}
                      {s.descripcion && <span className="mt-1 block text-sm text-primary/80">{s.descripcion}</span>}
                      <span className="mt-2 flex items-center gap-1 text-xs text-primary/70">
                        <Clock className="size-3.5" aria-hidden />
                        {s.duracionMinutos ? `${s.duracionMinutos} min` : 'Duración según el prestador'}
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
              <h2 className="mb-3 text-lg font-semibold">2. Prestador, día y horario</h2>
              <SelectorHorario
                negocioId={negocioId}
                servicioId={servicioId}
                empleadoId={empleadoId}
                fecha={fecha}
                seleccion={hora ? claveSlot(empleadoId || null, hora) : null}
                onEmpleado={(id) => actualizar({ empleado: id || null, hora: null })}
                onFecha={(f) => actualizar({ fecha: f, hora: null })}
                onSlot={(s) => actualizar({ hora: s.horaInicio })}
              />
            </Card>
          )}
        </div>

        <aside ref={resumenRef} aria-labelledby="titulo-resumen">
          <Card className="lg:sticky lg:top-4">
            <h2 id="titulo-resumen" className="text-lg font-semibold">
              Tu reserva
            </h2>
            <dl className="mt-3 space-y-2 text-sm">
              <div>
                <dt className="text-primary/70">Servicio</dt>
                <dd className="font-medium">{servicio?.nombre ?? '—'}</dd>
              </div>
              <div>
                <dt className="text-primary/70">Prestador</dt>
                <dd className="font-medium">{empleadoId ? (prestador?.nombreCompleto ?? '—') : 'Cualquiera disponible'}</dd>
              </div>
              <div>
                <dt className="text-primary/70">Día y hora</dt>
                <dd className="font-medium">{fecha && hora ? `${capitalizar(formatFechaLarga(fecha))} · ${formatHora(hora)} hs` : '—'}</dd>
              </div>
              <div>
                <dt className="text-primary/70">Lugar</dt>
                <dd className="font-medium">{n.direccionLocal}</dd>
              </div>
              <div className="border-t border-primary/10 pt-2">
                <dt className="text-primary/70">Total a pagar</dt>
                <dd className="text-xl font-bold">{servicio ? formatARS(servicio.montoArs) : '—'}</dd>
              </div>
            </dl>
            <p className="mt-3 text-xs text-primary/70">
              Al continuar, el horario queda reservado por <strong>15 minutos</strong> mientras pagás. Podés reprogramar sin costo hasta 48 hs antes; si cancelás, no se devuelve el dinero.
            </p>
            {errorReserva && (
              <div className="mt-3 space-y-2">
                <ErrorAlert error={errorReserva} titulo="No pudimos reservar" />
                {errorReserva.codigo === CODIGO_LIMITE_PENDIENTES && (
                  <Link to="/mis-turnos" className={`${clasesBoton('secundario', 'sm')} w-full`}>
                    Ver mis pagos pendientes
                  </Link>
                )}
              </div>
            )}
            <div className="mt-4">
              {!usuario ? (
                <Link to="/login" state={{ desde: `${location.pathname}${location.search}` }} className={`${clasesBoton('primario')} w-full`}>
                  <LogIn className="size-4" aria-hidden />
                  Ingresá para reservar
                </Link>
              ) : puedeReservar ? (
                <Button variante="acento" tamanio="lg" className="w-full" disabled={!servicioId || !fecha || !hora} cargando={reservar.isPending} onClick={confirmar} icono={<CalendarCheck className="size-5" aria-hidden />}>
                  Reservar y pagar
                </Button>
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
