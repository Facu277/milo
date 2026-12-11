import { ArrowLeft, CalendarClock } from 'lucide-react';
import { useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { useMiTurno, useReprogramar } from '../../api/cliente';
import { Alert } from '../../components/ui/Alert';
import { Button } from '../../components/ui/Button';
import { Card, PageHeader } from '../../components/ui/Card';
import { Cargando, ErrorAlert } from '../../components/ui/Estados';
import { HORAS_POLITICA_REPROGRAMACION } from '../../lib/config';
import { formatFechaLarga, formatHora, capitalizar } from '../../lib/format';
import { evaluarReprogramacion } from '../../lib/reglas';
import { useAhora } from '../../lib/reloj';
import { SelectorHorario, type SlotElegido } from '../publico/SelectorHorario';
import { CUALQUIERA, claveSlot } from '../publico/slots';
import { ResumenTurno } from './ResumenTurno';

/** Reprogramación: mismo servicio y mismo pago, otro horario libre (≥ 48 hs o tras emergencia). */
export function ReprogramarPage() {
  const { turnoId } = useParams();
  const navigate = useNavigate();
  const turno = useMiTurno(turnoId);
  const reprogramar = useReprogramar(turnoId ?? '');
  const ahora = useAhora();
  const [empleadoId, setEmpleadoId] = useState<string | null>(null);
  const [fecha, setFecha] = useState('');
  const [slot, setSlot] = useState<SlotElegido | null>(null);

  if (turno.isPending) return <Cargando />;
  if (turno.error || !turno.data) return <ErrorAlert error={turno.error} titulo="No encontramos este turno" />;
  const t = turno.data;
  const evaluacion = evaluarReprogramacion(t, ahora);
  // Tras una emergencia del prestador conviene empezar por "cualquiera disponible".
  const empleado = empleadoId ?? (t.esperandoDecisionCliente ? CUALQUIERA : t.empleadoId);

  const confirmar = () => {
    if (!slot || !fecha) return;
    reprogramar.mutate(
      { fecha, horaInicio: formatHora(slot.horaInicio), empleadoId: slot.empleadoId },
      {
        onSuccess: (nuevo) =>
          navigate(`/mis-turnos/${nuevo.id}`, {
            replace: true,
            state: { exito: `Listo: tu turno quedó reprogramado para el ${formatFechaLarga(nuevo.fecha)} a las ${formatHora(nuevo.horaInicio)} hs, sin costo adicional.` },
          }),
      },
    );
  };

  return (
    <div className="mx-auto max-w-6xl">
      <PageHeader
        antes={
          <Link to={`/mis-turnos/${t.id}`} className="inline-flex min-h-11 items-center gap-2 rounded-control text-md font-semibold text-secondary-strong hover:underline">
            <ArrowLeft className="size-5" aria-hidden /> Volver al turno
          </Link>
        }
        titulo={t.esperandoDecisionCliente ? 'Reprogramar sin cargo' : 'Reprogramar turno'}
        descripcion="Elegí quién te atiende, el día y un horario libre para el mismo servicio. El pago se traslada completo al turno nuevo."
      />
      {!evaluacion.habilitado ? (
        <Alert tipo="advertencia" titulo="Este turno ya no se puede reprogramar">
          {evaluacion.motivo === 'menos-de-48hs'
            ? `La reprogramación sin costo solo está disponible hasta ${HORAS_POLITICA_REPROGRAMACION} hs antes del turno.`
            : 'El estado actual del turno no permite reprogramarlo.'}
        </Alert>
      ) : (
        <div className="grid gap-6 lg:grid-cols-[minmax(0,1fr)_22rem]">
          <Card className="min-w-0">
            <SelectorHorario
              negocioId={t.negocioId}
              servicioId={t.servicioId}
              empleadoId={empleado}
              fecha={fecha}
              seleccion={slot ? claveSlot(slot.empleadoId, slot.horaInicio) : null}
              onEmpleado={(id) => {
                setEmpleadoId(id);
                setSlot(null);
              }}
              onFecha={(f) => {
                setFecha(f);
                setSlot(null);
              }}
              onSlot={setSlot}
            />
          </Card>
          <div className="min-w-0 space-y-4">
            <Card className="border-t-4 border-t-accent">
              <h2 className="text-sm font-semibold text-primary/75">Nuevo horario</h2>
              <p className="mt-1 text-xl font-bold">{slot && fecha ? `${capitalizar(formatFechaLarga(fecha))} · ${formatHora(slot.horaInicio)} hs` : 'Elegí un horario'}</p>
              {slot?.empleadoNombre && <p className="text-md">con {slot.empleadoNombre}</p>}
              <ErrorAlert error={reprogramar.error} className="mt-3" />
              <Button variante="acento" tamanio="lg" className="mt-4 w-full" disabled={!slot} cargando={reprogramar.isPending} onClick={confirmar} icono={<CalendarClock className="size-5" aria-hidden />}>
                Confirmar reprogramación
              </Button>
            </Card>
            <ResumenTurno turno={t} titulo="Turno actual" />
          </div>
        </div>
      )}
    </div>
  );
}
