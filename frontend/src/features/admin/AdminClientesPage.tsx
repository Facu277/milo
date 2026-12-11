import { Contact, Save, UserRound } from 'lucide-react';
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
      <PageHeader titulo="Cartera de clientes" descripcion="Acá están los clientes que confirmaron al menos un turno en tu negocio. Tocá uno para ver su historial y tus notas; sus datos son solo para gestionar reservas." />
      <EstadoConsulta consulta={cartera} vacio={<Vacio titulo="Todavía no tenés clientes en tu cartera." icono={Contact}>Se suman cuando confirman su primer turno.</Vacio>}>
        {(lista) => {
          const q = busqueda.trim().toLowerCase();
          const filtrados = q ? lista.filter((c) => `${c.nombreCompleto} ${c.email ?? ''} ${c.telefono ?? ''}`.toLowerCase().includes(q)) : lista;
          return (
            <div className="grid gap-5 lg:grid-cols-[24rem_minmax(0,1fr)]">
              <Card className="space-y-3">
                <Input etiqueta="Buscar" type="search" value={busqueda} onChange={(e) => setBusqueda(e.target.value)} placeholder="Nombre, email o teléfono" />
                <ul aria-label="Clientes" className="-mx-2 max-h-[32rem] divide-y divide-primary/10 overflow-y-auto">
                  {filtrados.map((c) => (
                    <li key={c.clienteId}>
                      <button
                        type="button"
                        onClick={() => setSeleccion(c.clienteId)}
                        aria-current={seleccion === c.clienteId ? 'true' : undefined}
                        className={`w-full rounded-control px-3 py-3 text-left text-md transition-colors ${seleccion === c.clienteId ? 'bg-secondary/10' : 'hover:bg-primary/5'}`}
                      >
                        <span className="flex items-center justify-between gap-2">
                          <span className="font-semibold">{c.nombreCompleto}</span>
                          {c.anonimizado && <Badge>Anonimizado</Badge>}
                        </span>
                        <span className="block text-sm text-primary/75">
                          {c.totalTurnos} turnos · último {c.ultimoTurno ? formatFechaCorta(c.ultimoTurno) : '—'}
                        </span>
                      </button>
                    </li>
                  ))}
                  {filtrados.length === 0 && <li className="px-3 py-3 text-md text-primary/75">No encontramos clientes con esa búsqueda.</li>}
                </ul>
              </Card>
              <div>
                {!seleccion ? (
                  <Vacio titulo="Elegí un cliente para ver su historial y notas." icono={UserRound}>Tocá un nombre de la lista.</Vacio>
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
          <span className="flex size-12 shrink-0 items-center justify-center rounded-full bg-linear-to-br from-accent/25 to-secondary/20">
            <UserRound className="size-6" aria-hidden />
          </span>
          <div className="min-w-0 text-md">
            <p className="text-2xl font-bold">{cliente.nombreCompleto}</p>
            {cliente.anonimizado ? (
              <p className="text-primary/75">El cliente ejerció su derecho de supresión: sus datos de contacto y notas ya no están disponibles.</p>
            ) : (
              <p className="break-words text-primary/80">
                {cliente.email} · {cliente.telefono}
              </p>
            )}
            <p className="text-sm text-primary/75">
              Cliente desde {formatFechaHora(cliente.primerTurnoAt)} · {cliente.totalTurnos} turnos
            </p>
          </div>
        </div>
      </Card>
      {!cliente.anonimizado && (
        <Card className="space-y-4">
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
            variante="primario"
            cargando={guardar.isPending}
            onClick={() => guardar.mutate({ clienteId: cliente.clienteId, notasInternas: notas.trim() || null }, { onSuccess: () => setGuardado(true) })}
            icono={<Save className="size-4" aria-hidden />}
          >
            Guardar notas
          </Button>
        </Card>
      )}
      <section aria-labelledby="titulo-historial">
        <h2 id="titulo-historial" className="mb-3 text-2xl font-bold">
          Historial en tu negocio
        </h2>
        {historial.length === 0 ? (
          <p className="rounded-control border border-dashed border-borde-fuerte bg-white p-4 text-md text-primary/75">Todavía no tiene turnos en tu negocio.</p>
        ) : (
          <div className="md:overflow-x-auto md:rounded-card md:border md:border-borde md:bg-white md:shadow-card">
            <table role="table" className="tabla-apilada w-full text-md md:min-w-[40rem]">
              <thead role="rowgroup" className="bg-base text-left text-sm font-semibold text-primary/75">
                <tr role="row">
                  <th role="columnheader" scope="col" className="px-5 py-3">Fecha</th>
                  <th role="columnheader" scope="col" className="px-3 py-3">Servicio</th>
                  <th role="columnheader" scope="col" className="px-3 py-3">Estado</th>
                  <th role="columnheader" scope="col" className="px-5 py-3 text-right">Monto</th>
                </tr>
              </thead>
              <tbody role="rowgroup" className="divide-y divide-primary/10">
                {historial.map((h) => (
                  <tr role="row" key={h.turnoId} className="align-top">
                    <td role="cell" className="px-5 py-3">
                      <span className="font-semibold">
                        {formatFechaCorta(h.fecha)} {formatHora(h.horaInicio)}
                      </span>
                      <p className="text-sm text-primary/75">{h.codigoReserva}</p>
                    </td>
                    <td role="cell" data-etiqueta="Servicio" className="px-3 py-3">
                      {h.servicioNombre}
                      <p className="text-sm text-primary/75">con {h.empleadoNombre}</p>
                    </td>
                    <td role="cell" data-etiqueta="Estado" className="px-3 py-3">
                      <EstadoTurnoBadge estado={h.estado} />
                      {h.canceladoPor && (
                        <p className="mt-1 text-sm text-primary/75">
                          Por {ETIQUETA_CANCELADO_POR[h.canceladoPor]} · {h.reembolsado ? 'reembolsado' : 'sin reembolso'}
                        </p>
                      )}
                    </td>
                    <td role="cell" data-etiqueta="Monto" className="px-5 py-3 text-right tabular-nums">
                      {formatARS(h.montoArs)}
                      {h.metodoPago && <p className="text-sm text-primary/75">{ETIQUETA_METODO_PAGO[h.metodoPago]}</p>}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>
    </div>
  );
}
