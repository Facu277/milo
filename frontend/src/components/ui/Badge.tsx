import type { EstadoNegocio, EstadoTurno } from '../../api/types';
import { ETIQUETA_ESTADO } from '../../lib/format';

type Tono = 'neutro' | 'acento' | 'secundario' | 'advertencia' | 'peligro' | 'primario';

const TONOS: Record<Tono, string> = {
  neutro: 'bg-primary/5 text-primary/80 ring-primary/15',
  primario: 'bg-primary text-white ring-primary',
  acento: 'bg-accent/15 text-accent-strong ring-accent/40',
  secundario: 'bg-secondary/15 text-secondary-strong ring-secondary/40',
  // Fondo al 10 %: con /15 el texto ámbar quedaba en 4,48:1 (< 4,5 de WCAG AA).
  advertencia: 'bg-warning/10 text-warning-strong ring-warning/50',
  peligro: 'bg-danger/10 text-danger-strong ring-danger/40',
};

export function Badge({ tono = 'neutro', children }: { tono?: Tono; children: React.ReactNode }) {
  return (
    <span className={`inline-flex items-center gap-1 rounded-full px-2.5 py-0.5 text-xs font-semibold ring-1 ring-inset ${TONOS[tono]}`}>
      {children}
    </span>
  );
}

/** Colores de estado de CLAUDE.md §5: CONFIRMADO acento, EN_CURSO secundario, PENDIENTE_PAGO advertencia, CANCELADO peligro. */
const TONO_ESTADO: Record<EstadoTurno, Tono> = {
  PENDIENTE_PAGO: 'advertencia',
  CONFIRMADO: 'acento',
  EN_CURSO: 'secundario',
  FINALIZADO: 'primario',
  REPROGRAMADO: 'neutro',
  CANCELADO: 'peligro',
};

/**
 * Badge del estado del turno. Tras una emergencia del prestador el backend mantiene el turno en
 * CONFIRMADO (con canceladoPor) hasta que el cliente decide: se muestra como aviso, no como confirmado.
 */
export function EstadoTurnoBadge({ estado, esperandoDecision = false }: { estado: EstadoTurno; esperandoDecision?: boolean }) {
  if (esperandoDecision) {
    return <Badge tono="advertencia">Cancelado por imprevisto · falta decisión</Badge>;
  }
  return <Badge tono={TONO_ESTADO[estado]}>{ETIQUETA_ESTADO[estado] ?? estado}</Badge>;
}

export function EstadoNegocioBadge({ estado }: { estado: EstadoNegocio }) {
  return <Badge tono={estado === 'HABILITADO' ? 'acento' : 'peligro'}>{estado === 'HABILITADO' ? 'Habilitado' : 'Deshabilitado'}</Badge>;
}
