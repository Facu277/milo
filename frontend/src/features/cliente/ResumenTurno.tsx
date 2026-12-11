import { MapPin } from 'lucide-react';
import type { Turno } from '../../api/types';
import { EstadoTurnoBadge } from '../../components/ui/Badge';
import { Card } from '../../components/ui/Card';
import { ETIQUETA_METODO_PAGO, formatARS, formatFechaLarga, formatHora, capitalizar } from '../../lib/format';

/** Ficha del turno: siempre muestra la dirección del local (atención 100 % presencial). */
export function ResumenTurno({ turno, titulo = 'Detalle del turno' }: { turno: Turno; titulo?: string }) {
  return (
    <Card>
      <div className="flex items-start justify-between gap-2">
        <h2 className="text-lg font-semibold">{titulo}</h2>
        <EstadoTurnoBadge estado={turno.estado} esperandoDecision={turno.esperandoDecisionCliente} />
      </div>
      <dl className="mt-3 space-y-2 text-sm">
        <Fila etiqueta="Código">{turno.codigoReserva}</Fila>
        <Fila etiqueta="Negocio">{turno.negocioNombre}</Fila>
        <Fila etiqueta="Servicio">{turno.servicioNombre}</Fila>
        <Fila etiqueta="Prestador">{turno.empleadoNombre}</Fila>
        <Fila etiqueta="Día">
          {capitalizar(formatFechaLarga(turno.fecha))}
        </Fila>
        <Fila etiqueta="Horario">
          {formatHora(turno.horaInicio)} a {formatHora(turno.horaFin)} hs
        </Fila>
        <Fila etiqueta="Lugar">
          <span className="flex items-start gap-1">
            <MapPin className="mt-0.5 size-4 shrink-0 text-secondary-strong" aria-hidden />
            {turno.lugar}
          </span>
        </Fila>
        <Fila etiqueta="Monto">
          <span className="text-base font-bold">{formatARS(turno.montoArs)}</span>
        </Fila>
        {turno.metodoPago && <Fila etiqueta="Medio de pago">{ETIQUETA_METODO_PAGO[turno.metodoPago]}</Fila>}
        {turno.estado === 'CANCELADO' && (
          <Fila etiqueta="Reembolso">{turno.reembolsado ? 'Reembolsado al 100 %' : 'Sin devolución'}</Fila>
        )}
        {turno.motivoCancelacion && <Fila etiqueta="Motivo">{turno.motivoCancelacion}</Fila>}
      </dl>
    </Card>
  );
}

function Fila({ etiqueta, children }: { etiqueta: string; children: React.ReactNode }) {
  return (
    <div className="grid grid-cols-[7rem_1fr] gap-2">
      <dt className="text-primary/60">{etiqueta}</dt>
      <dd className="font-medium">{children}</dd>
    </div>
  );
}
