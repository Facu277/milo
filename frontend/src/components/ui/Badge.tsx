import { AlertTriangle, Ban, CalendarClock, CheckCheck, CheckCircle2, Hourglass, PlayCircle, XCircle, type LucideIcon } from 'lucide-react';
import type { ReactNode } from 'react';
import type { EstadoNegocio, EstadoTurno } from '../../api/types';
import { ETIQUETA_ESTADO } from '../../lib/format';

type Tono = 'neutro' | 'acento' | 'secundario' | 'advertencia' | 'peligro' | 'primario';

const TONOS: Record<Tono, string> = {
  neutro: 'bg-neutro-suave text-primary ring-primary/20',
  primario: 'bg-primary text-white ring-primary',
  // Tintes opacos (ver index.css): el contraste no cambia según el fondo del padre.
  acento: 'bg-accent-suave text-accent-strong ring-accent/40',
  secundario: 'bg-secondary-suave text-secondary-strong ring-secondary/40',
  // Tinte al 10 %: con 15 % el texto ámbar quedaba en 4,48:1 (< 4,5 de WCAG AA).
  advertencia: 'bg-warning-suave text-warning-strong ring-warning/50',
  peligro: 'bg-danger-suave text-danger-strong ring-danger/40',
};

export function Badge({ tono = 'neutro', icono, children }: { tono?: Tono; icono?: ReactNode; children: ReactNode }) {
  return (
    <span className={`inline-flex items-center gap-1.5 max-w-full rounded-full px-3 py-1 text-xs font-semibold ring-1 ring-inset ${TONOS[tono]}`}>
      {icono}
      {children}
    </span>
  );
}

/**
 * MASTER §5: el color nunca es el único indicador del estado (ícono + texto + color).
 * PENDIENTE_PAGO amber, CONFIRMADO emerald, EN_CURSO sky, FINALIZADO slate, REPROGRAMADO sky,
 * CANCELADO red.
 */
const ESTILO_ESTADO: Record<EstadoTurno, { tono: Tono; Icono: LucideIcon }> = {
  PENDIENTE_PAGO: { tono: 'advertencia', Icono: Hourglass },
  CONFIRMADO: { tono: 'acento', Icono: CheckCircle2 },
  EN_CURSO: { tono: 'secundario', Icono: PlayCircle },
  FINALIZADO: { tono: 'neutro', Icono: CheckCheck },
  REPROGRAMADO: { tono: 'secundario', Icono: CalendarClock },
  CANCELADO: { tono: 'peligro', Icono: XCircle },
};

/**
 * Badge del estado del turno. Tras una emergencia del prestador el backend mantiene el turno en
 * CONFIRMADO (con canceladoPor) hasta que el cliente decide: se muestra como aviso, no como confirmado.
 */
export function EstadoTurnoBadge({ estado, esperandoDecision = false }: { estado: EstadoTurno; esperandoDecision?: boolean }) {
  if (esperandoDecision) {
    return (
      <Badge tono="advertencia" icono={<AlertTriangle className="size-4" aria-hidden />}>
        Cancelado por imprevisto · falta decisión
      </Badge>
    );
  }
  const { tono, Icono } = ESTILO_ESTADO[estado] ?? { tono: 'neutro' as Tono, Icono: CheckCircle2 };
  return (
    <Badge tono={tono} icono={<Icono className="size-4" aria-hidden />}>
      {ETIQUETA_ESTADO[estado] ?? estado}
    </Badge>
  );
}

export function EstadoNegocioBadge({ estado }: { estado: EstadoNegocio }) {
  const habilitado = estado === 'HABILITADO';
  return (
    <Badge tono={habilitado ? 'acento' : 'peligro'} icono={habilitado ? <CheckCircle2 className="size-4" aria-hidden /> : <Ban className="size-4" aria-hidden />}>
      {habilitado ? 'Habilitado' : 'Deshabilitado'}
    </Badge>
  );
}
