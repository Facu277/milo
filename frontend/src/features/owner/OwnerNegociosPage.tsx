import { Building2 } from 'lucide-react';
import { Link } from 'react-router-dom';
import { useOwnerNegocios } from '../../api/owner';
import { EstadoNegocioBadge } from '../../components/ui/Badge';
import { PageHeader } from '../../components/ui/Card';
import { EstadoConsulta, Vacio } from '../../components/ui/Estados';
import { formatFechaHora } from '../../lib/format';
import { CambioEstadoNegocio } from './CambioEstadoNegocio';

export function OwnerNegociosPage() {
  const negocios = useOwnerNegocios();
  return (
    <div>
      <PageHeader titulo="Negocios adheridos" descripcion="Acá ves todos los negocios de Milo. Tocá un nombre para ver el detalle, o usá “Deshabilitar” / “Habilitar” (te pedimos el motivo)." />
      <EstadoConsulta consulta={negocios} vacio={<Vacio titulo="No hay negocios registrados." icono={Building2}>Cuando un negocio se registre, aparece acá.</Vacio>}>
        {(lista) => (
          <div className="md:overflow-x-auto md:rounded-card md:border md:border-borde md:bg-white md:shadow-card">
            <table role="table" className="tabla-apilada w-full text-md md:min-w-[52rem]">
              <thead role="rowgroup" className="bg-base text-left text-sm font-semibold text-primary/75">
                <tr role="row">
                  <th role="columnheader" scope="col" className="px-5 py-3">Negocio</th>
                  <th role="columnheader" scope="col" className="px-3 py-3">Estado</th>
                  <th role="columnheader" scope="col" className="px-3 py-3 text-right">Equipo</th>
                  <th role="columnheader" scope="col" className="px-3 py-3 text-right">Servicios</th>
                  <th role="columnheader" scope="col" className="px-3 py-3 text-right">Turnos</th>
                  <th role="columnheader" scope="col" className="px-3 py-3">Alta</th>
                  <th role="columnheader" scope="col" className="px-5 py-3 text-right">Acciones</th>
                </tr>
              </thead>
              <tbody role="rowgroup" className="divide-y divide-primary/10">
                {lista.map((n) => (
                  <tr role="row" key={n.id} className="align-top">
                    <td role="cell" className="px-5 py-4">
                      <Link to={`/owner/negocios/${n.id}`} className="text-lg font-bold text-secondary-strong underline underline-offset-2 md:text-md">
                        {n.nombre}
                      </Link>
                      <p className="text-sm text-primary/75">{n.rubro}</p>
                      {n.motivoSuspension && <p className="mt-1 text-sm text-danger-strong">Motivo: {n.motivoSuspension}</p>}
                    </td>
                    <td role="cell" data-etiqueta="Estado" className="px-3 py-4">
                      <EstadoNegocioBadge estado={n.estado} />
                    </td>
                    <td role="cell" data-etiqueta="Equipo (registrados / declarados)" className="px-3 py-4 text-right tabular-nums">
                      {n.usuariosRegistrados} / {n.cantidadEmpleadosDeclarada}
                    </td>
                    <td role="cell" data-etiqueta="Servicios (activos / totales)" className="px-3 py-4 text-right tabular-nums">
                      {n.serviciosActivos} / {n.serviciosTotales}
                    </td>
                    <td role="cell" data-etiqueta="Turnos" className="px-3 py-4 text-right tabular-nums">{n.turnosTotales}</td>
                    <td role="cell" data-etiqueta="Alta" className="px-3 py-4 text-sm">{formatFechaHora(n.createdAt)}</td>
                    <td role="cell" className="px-5 py-4 text-right">
                      <CambioEstadoNegocio negocioId={n.id} nombre={n.nombre} estado={n.estado} />
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </EstadoConsulta>
    </div>
  );
}
