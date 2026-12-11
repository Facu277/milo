import { AlertOctagon, CalendarCheck, CheckCheck, MapPin, Play } from 'lucide-react';
import { useState } from 'react';
import { useAccionTurnoPrestador, useMisTurnosPrestador } from '../../api/empleado';
import { ESTADOS_TURNO, type EstadoTurno, type Turno } from '../../api/types';
import { EstadoTurnoBadge } from '../../components/ui/Badge';
import { Button } from '../../components/ui/Button';
import { Card, PageHeader } from '../../components/ui/Card';
import { ErrorAlert, EstadoConsulta, Vacio } from '../../components/ui/Estados';
import { Input, Select, Textarea } from '../../components/ui/Field';
import { Modal } from '../../components/ui/Modal';
import { ETIQUETA_ESTADO, formatARS, formatFechaLarga, formatHora, hoyArgentina, sumarDias, capitalizar } from '../../lib/format';
import { ClienteTurno } from '../admin/ClienteTurno';

/** Vista aislada del prestador: solo sus turnos (EMPLEADO, o ADMIN que también atiende). */
export function EmpleadoAgendaPage() {
  const [filtro, setFiltro] = useState<{ desde: string; hasta: string; estado: EstadoTurno | '' }>(() => {
    const hoy = hoyArgentina();
    return { desde: hoy, hasta: sumarDias(hoy, 14), estado: '' };
  });
  const turnos = useMisTurnosPrestador(filtro);
  const accion = useAccionTurnoPrestador();
  const [emergencia, setEmergencia] = useState<Turno | null>(null);

  const porDia = (lista: Turno[]) => {
    const grupos = new Map<string, Turno[]>();
    [...lista]
      .sort((a, b) => `${a.fecha}${a.horaInicio}`.localeCompare(`${b.fecha}${b.horaInicio}`))
      .forEach((t) => grupos.set(t.fecha, [...(grupos.get(t.fecha) ?? []), t]));
    return [...grupos.entries()];
  };

  return (
    <div>
      <PageHeader titulo="Mis turnos" descripcion="Acá ves tus turnos día por día. Tocá “Llegó: iniciar” cuando el cliente llega al local y “Finalizar” al terminar. Ante un imprevisto, cancelá indicando el motivo." />
      <Card className="mb-6 grid gap-4 sm:grid-cols-3">
        <h2 className="sr-only">Filtros</h2>
        <Input etiqueta="Desde" type="date" value={filtro.desde} onChange={(e) => e.target.value && setFiltro((f) => ({ ...f, desde: e.target.value }))} />
        <Input etiqueta="Hasta" type="date" value={filtro.hasta} min={filtro.desde} onChange={(e) => e.target.value && setFiltro((f) => ({ ...f, hasta: e.target.value }))} />
        <Select etiqueta="Estado" value={filtro.estado} onChange={(e) => setFiltro((f) => ({ ...f, estado: e.target.value as EstadoTurno | '' }))}>
          <option value="">Todos</option>
          {ESTADOS_TURNO.map((s) => (
            <option key={s} value={s}>
              {ETIQUETA_ESTADO[s]}
            </option>
          ))}
        </Select>
      </Card>
      <ErrorAlert error={accion.error} className="mb-4" />
      <EstadoConsulta consulta={turnos} vacio={<Vacio titulo="No tenés turnos en ese período." icono={CalendarCheck}>Probá ampliar el rango de fechas o elegí “Todos” en estado.</Vacio>}>
        {(lista) => (
          <div className="space-y-8">
            {porDia(lista).map(([fecha, delDia]) => (
              <section key={fecha} aria-label={formatFechaLarga(fecha)}>
                <h2 className="mb-3 flex items-center gap-2 text-2xl font-bold">
                  <span aria-hidden className="size-2.5 rounded-full bg-accent" />
                  {capitalizar(formatFechaLarga(fecha))}
                </h2>
                <ul className="space-y-3">
                  {delDia.map((t) => (
                    <li key={t.id}>
                      <Card className="flex flex-wrap items-center justify-between gap-4 border-l-4 border-l-secondary">
                        <div className="min-w-0 space-y-1 text-md">
                          <p className="text-lg font-bold">
                            {formatHora(t.horaInicio)}–{formatHora(t.horaFin)} · {t.servicioNombre}
                          </p>
                          <p>
                            Cliente: <ClienteTurno turno={t} />
                          </p>
                          <p className="flex items-start gap-1.5 text-sm text-primary/75">
                            <MapPin className="mt-0.5 size-4 shrink-0" aria-hidden /> {t.lugar} · {formatARS(t.montoArs)} · {t.codigoReserva}
                          </p>
                          {t.motivoCancelacion && <p className="text-sm text-primary/75">Motivo: {t.motivoCancelacion}</p>}
                          {t.esperandoDecisionCliente && <p className="text-sm font-semibold text-warning-strong">Cancelado por imprevisto: el cliente está eligiendo reprogramar o reembolso.</p>}
                        </div>
                        <div className="flex flex-wrap items-center gap-2">
                          <EstadoTurnoBadge estado={t.estado} esperandoDecision={t.esperandoDecisionCliente} />
                          {t.estado === 'CONFIRMADO' && !t.esperandoDecisionCliente && (
                            <>
                              <Button tamanio="sm" variante="secundario" disabled={accion.isPending} onClick={() => accion.mutate({ turnoId: t.id, accion: 'en-curso' })} icono={<Play className="size-4" aria-hidden />}>
                                Llegó: iniciar
                              </Button>
                              <Button tamanio="sm" variante="peligro-borde" onClick={() => setEmergencia(t)} icono={<AlertOctagon className="size-4" aria-hidden />}>
                                Cancelar por emergencia
                              </Button>
                            </>
                          )}
                          {t.estado === 'EN_CURSO' && (
                            <Button tamanio="sm" variante="acento" disabled={accion.isPending} onClick={() => accion.mutate({ turnoId: t.id, accion: 'finalizar' })} icono={<CheckCheck className="size-4" aria-hidden />}>
                              Finalizar
                            </Button>
                          )}
                        </div>
                      </Card>
                    </li>
                  ))}
                </ul>
              </section>
            ))}
          </div>
        )}
      </EstadoConsulta>
      {emergencia && <CancelacionEmergencia turno={emergencia} onCerrar={() => setEmergencia(null)} />}
    </div>
  );
}

function CancelacionEmergencia({ turno, onCerrar }: { turno: Turno; onCerrar: () => void }) {
  const accion = useAccionTurnoPrestador();
  const [motivo, setMotivo] = useState('');
  const [error, setError] = useState<string>();
  const confirmar = () => {
    if (!motivo.trim()) {
      setError('El motivo es obligatorio: se lo informamos al cliente.');
      return;
    }
    accion.mutate({ turnoId: turno.id, accion: 'cancelar-emergencia', motivo: motivo.trim() }, { onSuccess: onCerrar });
  };
  return (
    <Modal
      abierto
      tono="peligro"
      titulo="Cancelar por emergencia o imprevisto"
      onCerrar={onCerrar}
      pie={
        <>
          <Button variante="secundario" onClick={onCerrar}>
            Volver
          </Button>
          <Button variante="peligro" cargando={accion.isPending} onClick={confirmar}>
            Cancelar turno
          </Button>
        </>
      }
    >
      <p className="text-md">
        {turno.servicioNombre} del {formatFechaLarga(turno.fecha)} a las {formatHora(turno.horaInicio)} hs. El cliente recibe un email para <strong>reprogramar sin cargo</strong> o{' '}
        <strong>cancelar con reembolso del 100 %</strong>.
      </p>
      <Textarea etiqueta="Motivo" required value={motivo} onChange={(e) => setMotivo(e.target.value)} error={error} maxLength={1000} />
      <ErrorAlert error={accion.error} />
    </Modal>
  );
}
