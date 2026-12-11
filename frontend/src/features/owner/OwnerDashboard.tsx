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
      <PageHeader titulo="Métricas globales de Milo" descripcion="Salud de la plataforma SaaS y actividad de todos los negocios." />
      <EstadoConsulta consulta={metricas}>
        {(m) => (
          <div className="space-y-6">
            <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
              <Stat etiqueta="Negocios" valor={m.negocios.total} detalle={`${m.negocios.habilitados} habilitados · ${m.negocios.deshabilitados} deshabilitados`} icono={<Building2 className="size-5" aria-hidden />} />
              <Stat etiqueta="Turnos procesados" valor={m.turnosProcesados} detalle="Confirmados, en curso, finalizados y cancelados" icono={<CalendarCheck className="size-5" aria-hidden />} />
              <Stat etiqueta="Facturación bruta" valor={formatARS(m.facturacionBrutaArs)} detalle="Turnos pagados no reembolsados" icono={<Banknote className="size-5" aria-hidden />} />
              <Stat etiqueta="Equipos de negocios" valor={m.usuariosNegocio.total} detalle={`${m.usuariosNegocio.activos} activos (admins y empleados)`} icono={<UserSquare className="size-5" aria-hidden />} />
              <Stat etiqueta="Clientes registrados" valor={m.clientesRegistrados} detalle="Sin contar cuentas anonimizadas" icono={<Users className="size-5" aria-hidden />} />
              <Stat etiqueta="Emails simulados" valor={m.notificacionesSimuladas} detalle={<Link to="/bandeja" className="text-secondary-strong underline">Ver auditoría</Link>} icono={<Mail className="size-5" aria-hidden />} />
            </div>
            <div className="grid gap-4 lg:grid-cols-2">
              <Card>
                <h2 className="mb-3 font-semibold">Turnos por estado</h2>
                <Barras datos={ESTADOS_TURNO.map((e) => ({ etiqueta: ETIQUETA_ESTADO[e] ?? e, valor: m.turnosPorEstado[e] ?? 0 }))} />
              </Card>
              <Card>
                <h2 className="mb-3 font-semibold">Ranking de negocios por actividad</h2>
                <div className="overflow-x-auto">
                  <table className="w-full text-sm">
                    <thead className="text-left text-xs uppercase text-primary/70">
                      <tr>
                        <th scope="col" className="py-1">#</th>
                        <th scope="col">Negocio</th>
                        <th scope="col" className="text-right">Turnos</th>
                        <th scope="col" className="text-right">Facturación</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-primary/10">
                      {m.rankingNegocios.map((r) => (
                        <tr key={r.negocioId}>
                          <td className="py-2">{r.posicion}</td>
                          <td>
                            <Link to={`/owner/negocios/${r.negocioId}`} className="font-medium text-secondary-strong underline">
                              {r.nombre}
                            </Link>{' '}
                            <EstadoNegocioBadge estado={r.estado} />
                          </td>
                          <td className="text-right tabular-nums">{r.turnosProcesados}</td>
                          <td className="text-right tabular-nums">{formatARS(r.facturacionBrutaArs)}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              </Card>
            </div>
            <p className="text-xs text-primary/70">Generado: {formatFechaHora(m.generadoEn)}</p>
          </div>
        )}
      </EstadoConsulta>
    </div>
  );
}
