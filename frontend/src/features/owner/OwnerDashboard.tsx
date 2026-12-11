import { Banknote, Building2, CalendarCheck, Mail, Users, UserSquare } from 'lucide-react';
import { Link } from 'react-router-dom';
import { useOwnerMetricas } from '../../api/owner';
import { ESTADOS_TURNO } from '../../api/types';
import { EstadoNegocioBadge } from '../../components/ui/Badge';
import { Barras } from '../../components/ui/Barras';
import { Card, PageHeader, Stat } from '../../components/ui/Card';
import { EstadoConsulta } from '../../components/ui/Estados';
import { ETIQUETA_ESTADO, formatARS, formatFechaHora } from '../../lib/format';

export function OwnerDashboard() {
  const metricas = useOwnerMetricas();
  return (
    <div>
      <PageHeader titulo="Métricas globales de Milo" descripcion="Acá ves la salud de la plataforma y la actividad de todos los negocios. Tocá un negocio del ranking para ver su detalle." />
      <EstadoConsulta consulta={metricas}>
        {(m) => (
          <div className="space-y-8">
            <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3">
              <Stat etiqueta="Negocios" valor={m.negocios.total} detalle={`${m.negocios.habilitados} habilitados · ${m.negocios.deshabilitados} deshabilitados`} icono={<Building2 className="size-5" aria-hidden />} />
              <Stat etiqueta="Turnos procesados" valor={m.turnosProcesados} detalle="Confirmados, en curso, finalizados y cancelados" icono={<CalendarCheck className="size-5" aria-hidden />} />
              <Stat etiqueta="Facturación bruta" valor={formatARS(m.facturacionBrutaArs)} detalle="Turnos pagados no reembolsados" icono={<Banknote className="size-5" aria-hidden />} />
              <Stat etiqueta="Equipos de negocios" valor={m.usuariosNegocio.total} detalle={`${m.usuariosNegocio.activos} activos (admins y empleados)`} icono={<UserSquare className="size-5" aria-hidden />} />
              <Stat etiqueta="Clientes registrados" valor={m.clientesRegistrados} detalle="Sin contar cuentas anonimizadas" icono={<Users className="size-5" aria-hidden />} />
              <Stat etiqueta="Emails simulados" valor={m.notificacionesSimuladas} detalle={<Link to="/bandeja" className="font-semibold text-secondary-strong underline underline-offset-2">Ver auditoría</Link>} icono={<Mail className="size-5" aria-hidden />} />
            </div>
            <div className="grid gap-4 lg:grid-cols-2">
              <Card>
                <h2 className="mb-4 text-xl font-bold">Turnos por estado</h2>
                <Barras datos={ESTADOS_TURNO.map((e) => ({ etiqueta: ETIQUETA_ESTADO[e] ?? e, valor: m.turnosPorEstado[e] ?? 0 }))} />
              </Card>
              <Card>
                <h2 className="mb-4 text-xl font-bold">Ranking de negocios por actividad</h2>
                <div className="overflow-x-auto">
                  <table className="w-full text-md">
                    <thead className="text-left text-sm font-semibold text-primary/75">
                      <tr>
                        <th scope="col" className="py-2 pr-2">#</th>
                        <th scope="col" className="py-2 pr-2">Negocio</th>
                        <th scope="col" className="py-2 pr-2 text-right">Turnos</th>
                        <th scope="col" className="py-2 text-right">Facturación</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-primary/10">
                      {m.rankingNegocios.map((r) => (
                        <tr key={r.negocioId} className="align-top">
                          <td className="py-3 pr-2 font-bold">{r.posicion}</td>
                          <td className="py-3 pr-2">
                            <Link to={`/owner/negocios/${r.negocioId}`} className="font-semibold text-secondary-strong underline underline-offset-2">
                              {r.nombre}
                            </Link>
                            <span className="mt-1 block">
                              <EstadoNegocioBadge estado={r.estado} />
                            </span>
                          </td>
                          <td className="py-3 pr-2 text-right tabular-nums">{r.turnosProcesados}</td>
                          <td className="py-3 text-right tabular-nums">{formatARS(r.facturacionBrutaArs)}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              </Card>
            </div>
            <p className="text-sm text-primary/75">Generado: {formatFechaHora(m.generadoEn)}</p>
          </div>
        )}
      </EstadoConsulta>
    </div>
  );
}
