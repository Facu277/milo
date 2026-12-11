import { Save, UserRound } from 'lucide-react';
import { useState } from 'react';
import { useCartera, useClienteCartera, useGuardarNotas } from '../../api/admin';
import type { ClienteCarteraDetalle } from '../../api/types';
import { Alert } from '../../components/ui/Alert';
import { Badge, EstadoTurnoBadge } from '../../components/ui/Badge';
import { Button } from '../../components/ui/Button';
import { Card, PageHeader } from '../../components/ui/Card';
import { ErrorAlert, EstadoConsulta, Vacio } from '../../components/ui/Estados';
import { Input, Textarea } from '../../components/ui/Field';
import { ETIQUETA_CANCELADO_POR, ETIQUETA_METODO_PAGO, formatARS, formatFechaCorta, formatFechaHora, formatHora } from '../../lib/format';

/** Cartera del negocio: solo clientes vinculados (primer turno confirmado acá, Ley 25.326 arts. 4 y 10). */
export function AdminClientesPage() {
  const cartera = useCartera();
  const [seleccion, setSeleccion] = useState<string | null>(null);
  const [busqueda, setBusqueda] = useState('');
  const detalle = useClienteCartera(seleccion);

  return (
    <div>
      <PageHeader titulo="Cartera de clientes" descripcion="Clientes que confirmaron al menos un turno en tu negocio. Sus datos son solo para gestionar sus reservas." />
      <EstadoConsulta consulta={cartera} vacio={<Vacio titulo="Todavía no tenés clientes en tu cartera.">Se suman cuando confirman su primer turno.</Vacio>}>
        {(lista) => {
          const q = busqueda.trim().toLowerCase();
          const filtrados = q ? lista.filter((c) => `${c.nombreCompleto} ${c.email ?? ''} ${c.telefono ?? ''}`.toLowerCase().includes(q)) : lista;
          return (
            <div className="grid gap-4 lg:grid-cols-[22rem_1fr]">
              <Card className="space-y-3">
                <Input etiqueta="Buscar" type="search" value={busqueda} onChange={(e) => setBusqueda(e.target.value)} placeholder="Nombre, email o teléfono" />
                <ul className="max-h-[32rem] divide-y divide-primary/10 overflow-y-auto">
                  {filtrados.map((c) => (
                    <li key={c.clienteId}>
                      <button
                        type="button"
                        onClick={() => setSeleccion(c.clienteId)}
                        aria-current={seleccion === c.clienteId ? 'true' : undefined}
                        className={`w-full px-2 py-2 text-left text-sm ${seleccion === c.clienteId ? 'bg-secondary/10' : 'hover:bg-primary/5'}`}
                      >
                        <span className="flex items-center justify-between gap-2">
                          <span className="font-medium">{c.nombreCompleto}</span>
                          {c.anonimizado && <Badge>Anonimizado</Badge>}
                        </span>
                        <span className="block text-xs text-primary/60">
                          {c.totalTurnos} turnos · último {c.ultimoTurno ? formatFechaCorta(c.ultimoTurno) : '—'}
                        </span>
                      </button>
                    </li>
                  ))}
                  {filtrados.length === 0 && <li className="py-3 text-sm text-primary/60">Sin resultados.</li>}
                </ul>
              </Card>
              <div>
                {!seleccion ? (
                  <Vacio titulo="Elegí un cliente para ver su historial y notas." />
                ) : (
                  <EstadoConsulta consulta={detalle}>{(d) => <DetalleCliente key={d.cliente.clienteId} detalle={d} />}</EstadoConsulta>
                )}
              </div>
            </div>
          );
        }}
      </EstadoConsulta>
    </div>
  );
}

function DetalleCliente({ detalle }: { detalle: ClienteCarteraDetalle }) {
  const { cliente, historial } = detalle;
  const guardar = useGuardarNotas();
  const [notas, setNotas] = useState(cliente.notasInternas ?? '');
  const [guardado, setGuardado] = useState(false);

  return (
    <div className="space-y-4">
      <Card>
        <div className="flex items-start gap-3">
          <span className="rounded-lg bg-primary/5 p-2">
            <UserRound className="size-6" aria-hidden />
          </span>
          <div className="text-sm">
            <p className="text-lg font-semibold">{cliente.nombreCompleto}</p>
            {cliente.anonimizado ? (
              <p className="text-primary/70">El cliente ejerció su derecho de supresión: sus datos de contacto y notas ya no están disponibles.</p>
            ) : (
              <p className="text-primary/80">
                {cliente.email} · {cliente.telefono}
              </p>
            )}
            <p className="text-xs text-primary/60">
              Cliente desde {formatFechaHora(cliente.primerTurnoAt)} · {cliente.totalTurnos} turnos
            </p>
          </div>
        </div>
      </Card>
      {!cliente.anonimizado && (
        <Card className="space-y-3">
          <Textarea
            etiqueta="Notas internas"
            rows={4}
            maxLength={4000}
            value={notas}
            onChange={(e) => {
              setNotas(e.target.value);
              setGuardado(false);
            }}
            ayuda="Solo las ve tu negocio. El cliente puede pedir verlas (derecho de acceso, art. 14 Ley 25.326): escribí con respeto y solo lo necesario."
          />
          {guardado && <Alert tipo="exito">Notas guardadas.</Alert>}
          <ErrorAlert error={guardar.error} />
          <Button
            cargando={guardar.isPending}
            onClick={() => guardar.mutate({ clienteId: cliente.clienteId, notasInternas: notas.trim() || null }, { onSuccess: () => setGuardado(true) })}
            icono={<Save className="size-4" aria-hidden />}
          >
            Guardar notas
          </Button>
        </Card>
      )}
      <Card className="overflow-x-auto p-0">
        <h2 className="px-4 pt-4 font-semibold">Historial en tu negocio</h2>
        {historial.length === 0 ? (
          <p className="p-4 text-sm text-primary/60">Sin turnos.</p>
        ) : (
          <table className="mt-2 w-full min-w-[40rem] text-sm">
            <thead className="bg-primary/5 text-left text-xs uppercase text-primary/70">
              <tr>
                <th scope="col" className="px-4 py-2">Fecha</th>
                <th scope="col">Servicio</th>
                <th scope="col">Estado</th>
                <th scope="col" className="px-4 text-right">Monto</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-primary/10">
              {historial.map((h) => (
                <tr key={h.turnoId} className="align-top">
                  <td className="px-4 py-2">
                    {formatFechaCorta(h.fecha)} {formatHora(h.horaInicio)}
                    <p className="text-xs text-primary/60">{h.codigoReserva}</p>
                  </td>
                  <td className="py-2">
                    {h.servicioNombre}
                    <p className="text-xs text-primary/60">con {h.empleadoNombre}</p>
                  </td>
                  <td className="py-2">
                    <EstadoTurnoBadge estado={h.estado} />
                    {h.canceladoPor && (
                      <p className="text-xs text-primary/60">
                        Por {ETIQUETA_CANCELADO_POR[h.canceladoPor]} · {h.reembolsado ? 'reembolsado' : 'sin reembolso'}
                      </p>
                    )}
                  </td>
                  <td className="px-4 py-2 text-right tabular-nums">
                    {formatARS(h.montoArs)}
                    {h.metodoPago && <p className="text-xs text-primary/60">{ETIQUETA_METODO_PAGO[h.metodoPago]}</p>}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </Card>
    </div>
  );
}
