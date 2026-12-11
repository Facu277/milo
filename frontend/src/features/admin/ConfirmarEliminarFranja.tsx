import type { AgendaFranja } from '../../api/types';
import { ModalConfirmacion } from '../../components/ui/ModalConfirmacion';
import { DIAS_SEMANA, formatHora } from '../../lib/format';

/** "Lunes de 09:00 a 13:00 hs". */
function describirFranja(f: Pick<AgendaFranja, 'diaSemana' | 'horaInicio' | 'horaFin'>): string {
  return `${DIAS_SEMANA[f.diaSemana]} de ${formatHora(f.horaInicio)} a ${formatHora(f.horaFin)} hs`;
}

/**
 * Confirmación antes de eliminar una franja (admin y empleado): borrarla saca esos horarios del
 * portal de reservas y no se puede deshacer.
 */
export function ConfirmarEliminarFranja({
  franja,
  mostrarEmpleado,
  eliminando,
  error,
  onConfirmar,
  onCerrar,
}: {
  franja: AgendaFranja | null;
  mostrarEmpleado: boolean;
  eliminando: boolean;
  error: unknown;
  onConfirmar: (f: AgendaFranja) => void;
  onCerrar: () => void;
}) {
  return (
    <ModalConfirmacion
      abierto={franja !== null}
      titulo="Eliminar franja"
      textoConfirmar="Eliminar franja"
      cargando={eliminando}
      error={error}
      onCerrar={onCerrar}
      onConfirmar={() => franja && onConfirmar(franja)}
    >
      {franja && (
        <p>
          Vas a eliminar la franja del <strong>{describirFranja(franja)}</strong>
          {mostrarEmpleado ? ` de ${franja.empleadoNombre}` : ''}. Esos horarios dejan de ofrecerse en el portal de reservas. Los turnos ya
          reservados no se cancelan. Esta acción no se puede deshacer.
        </p>
      )}
    </ModalConfirmacion>
  );
}
