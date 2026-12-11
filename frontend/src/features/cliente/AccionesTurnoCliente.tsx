import { AlertTriangle, CalendarClock, CreditCard, RotateCcw, XCircle } from 'lucide-react';
import { Link } from 'react-router-dom';
import type { Turno } from '../../api/types';
import { Alert } from '../../components/ui/Alert';
import { clasesBoton } from '../../components/ui/clases';
import { CuentaRegresiva } from '../../components/ui/CuentaRegresiva';
import { HORAS_POLITICA_REPROGRAMACION } from '../../lib/config';
import { desfaseDe, evaluarReprogramacion, horasHastaTurno } from '../../lib/reglas';
import { useAhora } from '../../lib/reloj';

/** Texto de la política asimétrica de docs/03 §2. */
export function PoliticaCancelacion({ compacta = false }: { compacta?: boolean }) {
  if (compacta) {
    return (
      <p className="text-sm text-primary/75">
        Reprogramación sin costo hasta {HORAS_POLITICA_REPROGRAMACION} hs antes. Si cancelás sin reprogramar, no se devuelve el dinero.
      </p>
    );
  }
  return (
    <Alert tipo="info" titulo="Política de reprogramación y cancelación">
      <ul className="list-disc space-y-1.5 pl-5 text-md">
        <li>
          Podés <strong>reprogramar sin costo</strong> si faltan {HORAS_POLITICA_REPROGRAMACION} hs o más para el turno: el pago pasa completo al nuevo horario.
        </li>
        <li>
          A menos de {HORAS_POLITICA_REPROGRAMACION} hs ya no se puede reprogramar. Si no asistís, el negocio conserva el 100 % del importe.
        </li>
        <li>
          Si <strong>cancelás</strong> sin reprogramar, en cualquier momento, <strong>no se devuelve el dinero</strong> abonado.
        </li>
        <li>Si el prestador cancela por una emergencia, elegís reprogramar sin cargo o cancelar con reembolso del 100 %.</li>
      </ul>
    </Alert>
  );
}

/**
 * Acciones del cliente sobre un turno, aplicando la regla de 48 hs con el reloj actual
 * además de los flags {@code reprogramable}/{@code cancelable} que calcula el backend.
 */
export function AccionesTurnoCliente({ turno, conDetalle = true }: { turno: Turno; conDetalle?: boolean }) {
  const ahora = useAhora();
  const reprogramacion = evaluarReprogramacion(turno, ahora);
  const horas = horasHastaTurno(turno.fecha, turno.horaInicio, ahora);

  if (turno.estado === 'PENDIENTE_PAGO') {
    return (
      <div className="flex flex-wrap items-center gap-2">
        <CuentaRegresiva compacto bloqueoExpiraEn={turno.bloqueoExpiraEn} desfaseMs={desfaseDe(turno.id)} />
        <Link to={`/checkout/${turno.id}`} className={clasesBoton('acento', 'sm')}>
          <CreditCard className="size-4" aria-hidden /> Continuar pago
        </Link>
      </div>
    );
  }

  if (turno.esperandoDecisionCliente) {
    return (
      <div className="space-y-3">
        <Alert tipo="advertencia" titulo="El prestador canceló este turno por un imprevisto">
          {turno.motivoCancelacion && <p>Motivo: {turno.motivoCancelacion}</p>}
          <p>Elegí qué preferís hacer: no tiene costo para vos.</p>
        </Alert>
        <div className="flex flex-wrap gap-2">
          <Link to={`/mis-turnos/${turno.id}/reprogramar`} className={clasesBoton('acento', 'sm')}>
            <CalendarClock className="size-4" aria-hidden /> Reprogramar sin cargo
          </Link>
          <Link to={`/mis-turnos/${turno.id}/cancelar-con-reembolso`} className={clasesBoton('peligro-borde', 'sm')}>
            <RotateCcw className="size-4" aria-hidden /> Cancelar y recibir reembolso del 100 %
          </Link>
        </div>
      </div>
    );
  }

  const mostrarReprogramar = turno.estado === 'CONFIRMADO';
  return (
    <div className="space-y-3">
      <div className="flex flex-wrap gap-2">
        {conDetalle && (
          <Link to={`/mis-turnos/${turno.id}`} className={clasesBoton('secundario', 'sm')}>
            Ver detalle
          </Link>
        )}
        {mostrarReprogramar &&
          (reprogramacion.habilitado ? (
            <Link to={`/mis-turnos/${turno.id}/reprogramar`} className={clasesBoton('secundario', 'sm')}>
              <CalendarClock className="size-4" aria-hidden /> Reprogramar
            </Link>
          ) : (
            <button type="button" disabled className={clasesBoton('secundario', 'sm')} aria-describedby={`aviso-48-${turno.id}`}>
              <CalendarClock className="size-4" aria-hidden /> Reprogramar
            </button>
          ))}
        {turno.cancelable && (
          <Link to={`/mis-turnos/${turno.id}/cancelar`} className={clasesBoton('peligro-borde', 'sm')}>
            <XCircle className="size-4" aria-hidden /> Cancelar turno
          </Link>
        )}
      </div>
      {mostrarReprogramar && reprogramacion.motivo === 'menos-de-48hs' && (
        <p id={`aviso-48-${turno.id}`} className="flex items-start gap-2 text-sm font-semibold text-warning-strong">
          <AlertTriangle className="mt-0.5 size-4 shrink-0" aria-hidden />
          {horas > 0
            ? `Faltan menos de ${HORAS_POLITICA_REPROGRAMACION} hs para el turno: ya no se puede reprogramar. Si cancelás, no se devuelve el dinero.`
            : 'El turno ya comenzó o pasó: no se puede reprogramar.'}
        </p>
      )}
    </div>
  );
}
