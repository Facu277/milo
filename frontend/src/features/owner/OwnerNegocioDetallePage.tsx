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
      <Link to="/owner/negocios" className="inline-flex items-center gap-1 text-sm font-medium text-secondary-strong">
        <ArrowLeft className="size-4" aria-hidden /> Negocios
      </Link>
      <EstadoConsulta consulta={negocio}>
        {(n) => (
          <div className="space-y-6">
            <PageHeader
              titulo={n.nombre}
              descripcion={
                <span className="inline-flex flex-wrap items-center gap-2">
                  {n.rubro} <EstadoNegocioBadge estado={n.estado} />
                </span>
              }
              acciones={<CambioEstadoNegocio negocioId={n.id} nombre={n.nombre} estado={n.estado} />}
            />
            {n.motivoSuspension && <p className="text-sm text-danger-strong">Motivo de suspensión: {n.motivoSuspension}</p>}
            <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
              <Stat etiqueta="Turnos" valor={n.volumen.turnosTotales} />
              <Stat etiqueta="Facturación bruta" valor={formatARS(n.volumen.facturacionBrutaArs)} />
              <Stat etiqueta="Clientes en cartera" valor={n.volumen.clientesEnCartera} detalle="Solo el número (los datos son del negocio)" />
              <Stat etiqueta="Cobro configurado" valor={n.cobroConfigurado ? 'Sí' : 'No'} />
            </div>
            <div className="grid gap-4 lg:grid-cols-2">
              <Card className="space-y-2 text-sm">
                <h2 className="font-semibold">Datos</h2>
                <p className="flex items-start gap-1">
                  <MapPin className="mt-0.5 size-4 text-secondary-strong" aria-hidden /> {n.direccionLocal}
                </p>
                {n.descripcion && <p>{n.descripcion}</p>}
                <p>Teléfono: {n.telefono ?? '—'} · Email: {n.email ?? '—'}</p>
                <p>Empleados declarados: {n.cantidadEmpleados}</p>
                <p>Duración de servicios: {n.duracionDefinidaPorAdmin ? 'fija por el admin' : 'flexible por empleado'}</p>
                <p>Consentimiento Ley 25.326: {formatFechaHora(n.fechaConsentimiento)}</p>
                <p>Alta: {formatFechaHora(n.createdAt)}</p>
              </Card>
              <Card>
                <h2 className="mb-3 font-semibold">Turnos por estado</h2>
                <Barras datos={ESTADOS_TURNO.map((e) => ({ etiqueta: ETIQUETA_ESTADO[e] ?? e, valor: n.volumen.turnosPorEstado[e] ?? 0 }))} />
              </Card>
              <Card>
                <h2 className="mb-2 font-semibold">Equipo ({n.empleados.length})</h2>
                <ul className="divide-y divide-primary/10 text-sm">
                  {n.empleados.map((e) => (
                    <li key={e.id} className="flex items-center justify-between gap-2 py-2">
                      <span>
                        <span className="font-medium">{e.nombreCompleto}</span>
                        <span className="block text-xs text-primary/70">{e.email} · {e.especializacion ?? 'sin especialización'}</span>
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
                <h2 className="mb-2 font-semibold">Servicios ({n.servicios.length})</h2>
                <ul className="divide-y divide-primary/10 text-sm">
                  {n.servicios.map((s) => (
                    <li key={s.id} className="flex items-center justify-between gap-2 py-2">
                      <span>
                        <span className="font-medium">{s.nombre}</span>
                        <span className="block text-xs text-primary/70">{s.duracionMinutos ? `${s.duracionMinutos} min` : 'Duración flexible'}</span>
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
