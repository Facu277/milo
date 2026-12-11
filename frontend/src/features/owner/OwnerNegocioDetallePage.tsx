import { ArrowLeft, MapPin } from 'lucide-react';
import { Link, useParams } from 'react-router-dom';
import { useOwnerNegocio } from '../../api/owner';
import { ESTADOS_TURNO } from '../../api/types';
import { Badge, EstadoNegocioBadge } from '../../components/ui/Badge';
import { Barras } from '../../components/ui/Barras';
import { Card, PageHeader, Stat } from '../../components/ui/Card';
import { EstadoConsulta } from '../../components/ui/Estados';
import { ETIQUETA_ESTADO, formatARS, formatFechaHora } from '../../lib/format';
import { CambioEstadoNegocio } from './CambioEstadoNegocio';

export function OwnerNegocioDetallePage() {
  const { negocioId } = useParams();
  const negocio = useOwnerNegocio(negocioId);
  return (
    <div className="space-y-4">
      <EstadoConsulta consulta={negocio}>
        {(n) => (
          <div className="space-y-6">
            <PageHeader
              antes={
                <Link to="/owner/negocios" className="inline-flex min-h-11 items-center gap-2 rounded-control text-md font-semibold text-secondary-strong hover:underline">
                  <ArrowLeft className="size-5" aria-hidden /> Negocios
                </Link>
              }
              titulo={n.nombre}
              descripcion={
                <span className="flex flex-col gap-2">
                  <span className="inline-flex flex-wrap items-center gap-2">
                    {n.rubro} <EstadoNegocioBadge estado={n.estado} />
                  </span>
                  <span>Revisá la actividad del negocio. Si hace falta, podés deshabilitarlo indicando el motivo.</span>
                </span>
              }
              acciones={<CambioEstadoNegocio negocioId={n.id} nombre={n.nombre} estado={n.estado} />}
            />
            {n.motivoSuspension && <p className="text-md font-semibold text-danger-strong">Motivo de suspensión: {n.motivoSuspension}</p>}
            <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
              <Stat etiqueta="Turnos" valor={n.volumen.turnosTotales} />
              <Stat etiqueta="Facturación bruta" valor={formatARS(n.volumen.facturacionBrutaArs)} />
              <Stat etiqueta="Clientes en cartera" valor={n.volumen.clientesEnCartera} detalle="Solo el número (los datos son del negocio)" />
              <Stat etiqueta="Cobro configurado" valor={n.cobroConfigurado ? 'Sí' : 'No'} />
            </div>
            <div className="grid gap-4 lg:grid-cols-2">
              <Card className="space-y-2 text-md">
                <h2 className="mb-2 text-xl font-bold">Datos</h2>
                <p className="flex items-start gap-1">
                  <MapPin className="mt-1 size-4 shrink-0 text-secondary-strong" aria-hidden /> {n.direccionLocal}
                </p>
                {n.descripcion && <p>{n.descripcion}</p>}
                <p>Teléfono: {n.telefono ?? '—'} · Email: {n.email ?? '—'}</p>
                <p>Empleados declarados: {n.cantidadEmpleados}</p>
                <p>Duración de servicios: {n.duracionDefinidaPorAdmin ? 'fija por el admin' : 'flexible por empleado'}</p>
                <p>Consentimiento Ley 25.326: {formatFechaHora(n.fechaConsentimiento)}</p>
                <p>Alta: {formatFechaHora(n.createdAt)}</p>
              </Card>
              <Card>
                <h2 className="mb-4 text-xl font-bold">Turnos por estado</h2>
                <Barras datos={ESTADOS_TURNO.map((e) => ({ etiqueta: ETIQUETA_ESTADO[e] ?? e, valor: n.volumen.turnosPorEstado[e] ?? 0 }))} />
              </Card>
              <Card>
                <h2 className="mb-2 text-xl font-bold">Equipo ({n.empleados.length})</h2>
                <ul className="divide-y divide-primary/10 text-md">
                  {n.empleados.map((e) => (
                    <li key={e.id} className="flex flex-wrap items-center justify-between gap-2 py-3">
                      <span className="min-w-0">
                        <span className="font-semibold">{e.nombreCompleto}</span>
                        <span className="block break-words text-sm text-primary/75">{e.email} · {e.especializacion ?? 'sin especialización'}</span>
                      </span>
                      <span className="flex gap-1">
                        <Badge>{e.rol}</Badge>
                        {!e.activo && <Badge tono="peligro">Inactivo</Badge>}
                      </span>
                    </li>
                  ))}
                </ul>
              </Card>
              <Card>
                <h2 className="mb-2 text-xl font-bold">Servicios ({n.servicios.length})</h2>
                <ul className="divide-y divide-primary/10 text-md">
                  {n.servicios.map((s) => (
                    <li key={s.id} className="flex flex-wrap items-center justify-between gap-2 py-3">
                      <span className="min-w-0">
                        <span className="font-semibold">{s.nombre}</span>
                        <span className="block text-sm text-primary/75">{s.duracionMinutos ? `${s.duracionMinutos} min` : 'Duración flexible'}</span>
                      </span>
                      <span className="flex items-center gap-2">
                        <span className="font-semibold">{formatARS(s.montoArs)}</span>
                        {!s.activo && <Badge tono="peligro">Inactivo</Badge>}
                      </span>
                    </li>
                  ))}
                </ul>
              </Card>
            </div>
          </div>
        )}
      </EstadoConsulta>
    </div>
  );
}
