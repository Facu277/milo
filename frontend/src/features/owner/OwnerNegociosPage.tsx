import { Link } from 'react-router-dom';
import { useOwnerNegocios } from '../../api/owner';
import { EstadoNegocioBadge } from '../../components/ui/Badge';
import { Card, PageHeader } from '../../components/ui/Card';
import { EstadoConsulta, Vacio } from '../../components/ui/Estados';
import { formatFechaHora } from '../../lib/format';
import { CambioEstadoNegocio } from './CambioEstadoNegocio';

export function OwnerNegociosPage() {
  const negocios = useOwnerNegocios();
  return (
    <div>
      <PageHeader titulo="Negocios adheridos" descripcion="Gobernanza: inspeccioná cada negocio y habilitalo o deshabilitalo con registro de motivo." />
      <EstadoConsulta consulta={negocios} vacio={<Vacio titulo="No hay negocios registrados." />}>
        {(lista) => (
          <Card className="overflow-x-auto p-0">
            <table className="w-full min-w-[48rem] text-sm">
              <thead className="bg-primary/5 text-left text-xs uppercase text-primary/70">
                <tr>
                  <th scope="col" className="px-4 py-2">Negocio</th>
                  <th scope="col">Estado</th>
                  <th scope="col" className="text-right">Equipo</th>
                  <th scope="col" className="text-right">Servicios</th>
                  <th scope="col" className="text-right">Turnos</th>
                  <th scope="col">Alta</th>
                  <th scope="col" className="px-4 text-right">Acciones</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-primary/10">
                {lista.map((n) => (
                  <tr key={n.id} className="align-top">
                    <td className="px-4 py-3">
                      <Link to={`/owner/negocios/${n.id}`} className="font-medium text-secondary-strong underline">
                        {n.nombre}
                      </Link>
                      <p className="text-xs text-primary/60">{n.rubro}</p>
                      {n.motivoSuspension && <p className="mt-1 text-xs text-danger-strong">Motivo: {n.motivoSuspension}</p>}
                    </td>
                    <td className="py-3">
                      <EstadoNegocioBadge estado={n.estado} />
                    </td>
                    <td className="py-3 text-right tabular-nums">
                      {n.usuariosRegistrados} / {n.cantidadEmpleadosDeclarada}
                    </td>
                    <td className="py-3 text-right tabular-nums">
                      {n.serviciosActivos} / {n.serviciosTotales}
                    </td>
                    <td className="py-3 text-right tabular-nums">{n.turnosTotales}</td>
                    <td className="py-3 text-xs">{formatFechaHora(n.createdAt)}</td>
                    <td className="px-4 py-3 text-right">
                      <CambioEstadoNegocio negocioId={n.id} nombre={n.nombre} estado={n.estado} />
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </Card>
        )}
      </EstadoConsulta>
    </div>
  );
}
