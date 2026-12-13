import type { ReactNode } from 'react';
import type { EstadoNegocio, EstadoTurno } from '../../api/types';
import { ETIQUETA_ESTADO } from '../../lib/format';

type Tono = 'neutro' | 'acento' | 'secundario' | 'advertencia' | 'peligro' | 'primario';

const TONOS: Record<Tono, { caja: string; punto: string }> = {
  neutro: { caja: 'bg-neutro-suave text-primary', punto: 'bg-primary/60' },
  primario: { caja: 'bg-primary text-white', punto: 'bg-accent' },
  // Tintes opacos (ver index.css): el contraste no cambia según el fondo del padre.
  acento: { caja: 'bg-accent-suave text-accent-strong', punto: 'bg-accent' },
  secundario: { caja: 'bg-secondary-suave text-secondary-strong', punto: 'bg-secondary' },
  // Tinte al 10 %: con 15 % el texto ámbar quedaba en 4,48:1 (< 4,5 de WCAG AA).
  advertencia: { caja: 'bg-warning-suave text-warning-strong', punto: 'bg-warning' },
  peligro: { caja: 'bg-danger-suave text-danger-strong', punto: 'bg-danger' },
};

/**
 * Etiqueta de estado. El estado SIEMPRE se lee en el texto (WCAG 1.4.1): el punto de color es
 * un refuerzo visual, no un ícono que haya que interpretar.
 */
export function Badge({ tono = 'neutro', children }: { tono?: Tono; children: ReactNode }) {
  const { caja, punto } = TONOS[tono];
  return (
    <span className={`inline-flex max-w-full items-center gap-2 rounded-md px-2.5 py-1 text-xs font-semibold ${caja}`}>
      <span aria-hidden className={`size-1.5 shrink-0 rounded-full ${punto}`} />
      {children}
    </span>
  );
}

/** PENDIENTE_PAGO amber, CONFIRMADO emerald, EN_CURSO sky, FINALIZADO slate, REPROGRAMADO sky, CANCELADO red. */
const TONO_ESTADO: Record<EstadoTurno, Tono> = {
  PENDIENTE_PAGO: 'advertencia',
  CONFIRMADO: 'acento',
  EN_CURSO: 'secundario',
  FINALIZADO: 'neutro',
  REPROGRAMADO: 'secundario',
  CANCELADO: 'peligro',
};

/**
 * Badge del estado del turno. Tras una emergencia del prestador el backend mantiene el turno en
 * CONFIRMADO (con canceladoPor) hasta que el cliente decide: se muestra como aviso, no como confirmado.
 */
export function EstadoTurnoBadge({ estado, esperandoDecision = false }: { estado: EstadoTurno; esperandoDecision?: boolean }) {
  if (esperandoDecision) {
    return <Badge tono="advertencia">Cancelado por imprevisto, falta tu decisión</Badge>;
  }
  return <Badge tono={TONO_ESTADO[estado] ?? 'neutro'}>{ETIQUETA_ESTADO[estado] ?? estado}</Badge>;
}

export function EstadoNegocioBadge({ estado }: { estado: EstadoNegocio }) {
  const habilitado = estado === 'HABILITADO';
  return <Badge tono={habilitado ? 'acento' : 'peligro'}>{habilitado ? 'Habilitado' : 'Deshabilitado'}</Badge>;
}
