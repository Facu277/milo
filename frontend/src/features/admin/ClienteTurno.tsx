import { EyeOff } from 'lucide-react';
import type { Turno } from '../../api/types';

/**
 * Cliente de un turno visto por el personal del negocio. En checkouts sin pago el backend
 * envía {@code clienteId = null} y el nombre enmascarado ("J***"): se aclara el motivo.
 */
export function ClienteTurno({ turno }: { turno: Pick<Turno, 'clienteId' | 'clienteNombre'> }) {
  if (turno.clienteId === null) {
    return (
      <span className="inline-flex items-center gap-1" title="Ley 25.326: la identidad del cliente se revela cuando se acredita el pago.">
        <EyeOff className="size-3.5 text-primary/50" aria-hidden />
        {turno.clienteNombre}
        <span className="sr-only"> (oculto hasta que se acredite el pago)</span>
      </span>
    );
  }
  return <span>{turno.clienteNombre}</span>;
}
