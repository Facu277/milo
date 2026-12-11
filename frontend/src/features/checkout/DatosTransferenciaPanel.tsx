import { Landmark } from 'lucide-react';
import type { ReactNode } from 'react';
import type { DatosTransferencia } from '../../api/types';
import { BotonCopiar } from '../../components/ui/BotonCopiar';
import { formatARS, montoParaTransferir } from '../../lib/format';

/**
 * Datos bancarios del negocio para pagar un turno por transferencia. CBU y alias son
 * opcionales (el backend garantiza al menos uno; si no hay ninguno responde 409 y esta vista
 * no se muestra). Los valores solo se renderizan: no se loguean ni se guardan en storage.
 */
export function DatosTransferenciaPanel({ datos }: { datos: DatosTransferencia }) {
  return (
    <section aria-labelledby="datos-transferencia-titulo" className="rounded-lg border border-secondary/40 bg-secondary/5 p-4">
      <h3 id="datos-transferencia-titulo" className="flex items-center gap-2 text-sm font-semibold">
        <Landmark className="size-4 text-secondary-strong" aria-hidden />
        Datos para transferir a {datos.negocioNombre}
      </h3>
      <dl className="mt-3 divide-y divide-primary/10 text-sm">
        <Fila titulo="Negocio">{datos.negocioNombre}</Fila>
        {datos.cbu && (
          <Fila titulo="CBU" accion={<BotonCopiar valor={datos.cbu} etiqueta="CBU" />}>
            <span className="font-mono break-all tabular-nums">{datos.cbu}</span>
          </Fila>
        )}
        {datos.cbuAlias && (
          <Fila titulo="Alias" accion={<BotonCopiar valor={datos.cbuAlias} etiqueta="alias" />}>
            <span className="font-mono break-all">{datos.cbuAlias}</span>
          </Fila>
        )}
        <Fila titulo="Monto exacto" accion={<BotonCopiar valor={montoParaTransferir(datos.montoArs)} etiqueta="monto" />}>
          <span className="font-semibold">{formatARS(datos.montoArs)}</span>
        </Fila>
        <Fila titulo="Concepto / referencia">
          <span className="font-mono">{datos.codigoReserva}</span>
        </Fila>
      </dl>
      <p className="mt-3 text-xs text-primary/70">
        Usá el código <span className="font-mono font-semibold">{datos.codigoReserva}</span> como concepto o referencia para que el negocio identifique tu pago.
      </p>
    </section>
  );
}

function Fila({ titulo, accion, children }: { titulo: string; accion?: ReactNode; children: ReactNode }) {
  return (
    <div className="py-2">
      <dt className="text-xs font-medium text-primary/70">{titulo}</dt>
      <dd className="mt-0.5 flex items-start justify-between gap-3 text-primary">
        <span className="min-w-0">{children}</span>
        {accion}
      </dd>
    </div>
  );
}
