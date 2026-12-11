import { Banknote, CalendarCheck, Receipt, TrendingUp, Users } from 'lucide-react';
import { useState } from 'react';
import { useMetricasAdmin } from '../../api/admin';
import { ESTADOS_TURNO, type MetricasAdmin } from '../../api/types';
import { Barras } from '../../components/ui/Barras';
import { Card, PageHeader, Stat } from '../../components/ui/Card';
import { EstadoConsulta } from '../../components/ui/Estados';
import { Input } from '../../components/ui/Field';
import {
  ETIQUETA_CANCELADO_POR,
  ETIQUETA_ESTADO,
  ETIQUETA_METODO_PAGO,
  formatARS,
  formatFechaHora,
  formatPorcentaje,
  hoyArgentina,
  nombreDia,
  sumarDias,
} from '../../lib/format';

const n = (v: unknown) => Number(v ?? 0);

/** Tablero del ADMIN (docs/01 §3): dimensión económica, operativa y de clientes. */
export function AdminDashboard() {
  const [rango, setRango] = useState(() => {
    const hoy = hoyArgentina();
    return { desde: sumarDias(hoy, -30), hasta: hoy };
  });
  const metricas = useMetricasAdmin(rango.desde, rango.hasta);

  return (
    <div>
      <PageHeader
        titulo="Métricas del negocio"
        descripcion="Acá ves cómo le va a tu negocio: facturación, operación y clientes. Cambiá las fechas para ver otro período."
        acciones={
          <div className="grid w-full grid-cols-1 gap-3 min-[400px]:grid-cols-2 sm:w-auto">
            <Input etiqueta="Desde" type="date" value={rango.desde} max={rango.hasta} onChange={(e) => e.target.value && setRango((r) => ({ ...r, desde: e.target.value }))} />
            <Input etiqueta="Hasta" type="date" value={rango.hasta} min={rango.desde} onChange={(e) => e.target.value && setRango((r) => ({ ...r, hasta: e.target.value }))} />
          </div>
        }
      />
      <EstadoConsulta consulta={metricas}>{(m) => <Tablero m={m} />}</EstadoConsulta>
    </div>
  );
}

function Tablero({ m }: { m: MetricasAdmin }) {
  const { economica: e, operativa: o, clientes: c } = m;
  const variacion = e.variacionPorcentual === null ? null : n(e.variacionPorcentual);
  return (
    <div className="space-y-10">
      <section aria-labelledby="dim-economica" className="space-y-4">
        <h2 id="dim-economica" className="text-2xl font-bold">
          Económica
        </h2>
        <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
          <Stat
            etiqueta="Facturación"
            valor={formatARS(e.facturacionTotal)}
            detalle={
              <span className={variacion === null ? '' : variacion >= 0 ? 'text-accent-strong' : 'text-danger-strong'}>
                {variacion === null ? 'Sin período anterior para comparar' : `${variacion >= 0 ? '▲' : '▼'} ${formatPorcentaje(variacion)} vs. período anterior (${formatARS(e.facturacionPeriodoAnterior)})`}
              </span>
            }
            icono={<Banknote className="size-5" aria-hidden />}
          />
          <Stat etiqueta="Ticket promedio" valor={formatARS(e.ticketPromedio)} detalle={`${e.reservasFacturables} reservas facturables`} icono={<Receipt className="size-5" aria-hidden />} />
          <Stat
            etiqueta="Retenido por cancelaciones"
            valor={formatARS(e.balanceCancelaciones.retenidoPorCancelacionesCliente)}
            detalle={`${e.balanceCancelaciones.cantidadRetenidas} cancelaciones de clientes`}
          />
          <Stat
            etiqueta="Reembolsado por emergencias"
            valor={formatARS(e.balanceCancelaciones.reembolsadoPorEmergencias)}
            detalle={`${e.balanceCancelaciones.cantidadReembolsadas} reembolsos · balance ${formatARS(e.balanceCancelaciones.balanceNeto)}`}
          />
        </div>
        <div className="grid gap-4 lg:grid-cols-3">
          <Card>
            <h3 className="mb-4 text-lg font-bold">Ingresos por servicio</h3>
            <Barras datos={e.porServicio.map((s) => ({ etiqueta: `${s.servicioNombre} (${s.cantidad})`, valor: n(s.total) }))} formato={formatARS} tono="bg-accent" />
          </Card>
          <Card>
            <h3 className="mb-4 text-lg font-bold">Ingresos por empleado</h3>
            <Barras datos={e.porEmpleado.map((s) => ({ etiqueta: `${s.empleadoNombre} (${s.cantidad})`, valor: n(s.total) }))} formato={formatARS} tono="bg-accent" />
          </Card>
          <Card>
            <h3 className="mb-4 text-lg font-bold">Medios de pago</h3>
            <Barras
              datos={Object.entries(e.porMedioDePago).map(([k, v]) => ({ etiqueta: `${ETIQUETA_METODO_PAGO[k] ?? k} (${v?.cantidad ?? 0})`, valor: n(v?.total) }))}
              formato={formatARS}
              tono="bg-secondary"
            />
          </Card>
        </div>
        <Card>
          <h3 className="mb-4 text-lg font-bold">Facturación por semana</h3>
          <Barras datos={e.porSemana.map((p) => ({ etiqueta: `Semana del ${p.periodo} (${p.cantidad})`, valor: n(p.total) }))} formato={formatARS} tono="bg-primary" />
        </Card>
      </section>

      <section aria-labelledby="dim-operativa" className="space-y-4">
        <h2 id="dim-operativa" className="text-2xl font-bold">
          Operativa
        </h2>
        <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
          <Stat etiqueta="Turnos del período" valor={o.totalTurnos} icono={<CalendarCheck className="size-5" aria-hidden />} />
          <Stat etiqueta="Tasa de cancelación" valor={formatPorcentaje(o.tasaCancelacion)} />
          <Stat etiqueta="Tasa de reprogramación" valor={formatPorcentaje(o.tasaReprogramacion)} />
          <Stat etiqueta="Esperando decisión del cliente" valor={o.esperandoDecisionCliente} detalle="Cancelados por emergencia sin respuesta" />
        </div>
        <div className="grid gap-4 lg:grid-cols-2">
          <Card>
            <h3 className="mb-4 text-lg font-bold">Turnos por estado</h3>
            <Barras
              datos={ESTADOS_TURNO.filter((s) => s !== 'PENDIENTE_PAGO').map((s) => ({ etiqueta: `${ETIQUETA_ESTADO[s]} (${formatPorcentaje(o.porEstado[s]?.porcentaje)})`, valor: o.porEstado[s]?.cantidad ?? 0 }))}
            />
          </Card>
          <Card>
            <h3 className="mb-4 text-lg font-bold">Ocupación por empleado</h3>
            <Barras
              datos={o.ocupacionPorEmpleado.map((x) => ({ etiqueta: `${x.empleadoNombre} (${Math.round(x.minutosReservados / 60)} de ${Math.round(x.minutosDisponibles / 60)} hs)`, valor: n(x.tasaOcupacion) }))}
              formato={(v) => formatPorcentaje(v)}
              tono="bg-secondary"
            />
          </Card>
          <Card>
            <h3 className="mb-4 text-lg font-bold">Demanda por franja horaria</h3>
            <Barras datos={o.demandaPorHora.map((d) => ({ etiqueta: `${String(d.hora).padStart(2, '0')}:00`, valor: d.cantidad }))} tono="bg-warning" />
          </Card>
          <Card>
            <h3 className="mb-4 text-lg font-bold">Demanda por día</h3>
            <Barras datos={o.demandaPorDiaSemana.map((d) => ({ etiqueta: nombreDia(d.dia), valor: d.cantidad }))} tono="bg-warning" />
          </Card>
        </div>
        <Card>
          <h3 className="mb-4 text-lg font-bold">Motivos de cancelación</h3>
          {o.rankingMotivosCancelacion.length === 0 ? (
            <p className="text-md text-primary/75">Sin cancelaciones en el período.</p>
          ) : (
            <ul className="divide-y divide-primary/10 text-md">
              {o.rankingMotivosCancelacion.map((r, i) => (
                <li key={`${r.canceladoPor}-${i}`} className="flex justify-between gap-2 py-2">
                  <span>
                    {r.motivo} <span className="text-sm text-primary/75">· por {ETIQUETA_CANCELADO_POR[r.canceladoPor] ?? r.canceladoPor}</span>
                  </span>
                  <span className="font-semibold">{r.cantidad}</span>
                </li>
              ))}
            </ul>
          )}
        </Card>
      </section>

      <section aria-labelledby="dim-clientes" className="space-y-4">
        <h2 id="dim-clientes" className="text-2xl font-bold">
          Clientes
        </h2>
        <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
          <Stat etiqueta="Atendidos" valor={c.clientesAtendidos} detalle={`${c.nuevos} nuevos · ${c.recurrentes} recurrentes`} icono={<Users className="size-5" aria-hidden />} />
          <Stat etiqueta="En cartera" valor={c.clientesEnCartera} />
          <Stat etiqueta="Retención" valor={formatPorcentaje(c.tasaRetencion)} detalle={`${c.clientesRetenidos} con 2+ turnos finalizados`} icono={<TrendingUp className="size-5" aria-hidden />} />
        </div>
        <div className="grid gap-4 lg:grid-cols-2">
          <Card>
            <h3 className="mb-4 text-lg font-bold">Top por frecuencia</h3>
            <Barras datos={c.topPorFrecuencia.map((t) => ({ etiqueta: t.nombre, valor: t.turnos }))} formato={(v) => `${v} turnos`} />
          </Card>
          <Card>
            <h3 className="mb-4 text-lg font-bold">Top por gasto</h3>
            <Barras datos={c.topPorGasto.map((t) => ({ etiqueta: t.nombre, valor: n(t.gastoTotal) }))} formato={formatARS} tono="bg-accent" />
          </Card>
        </div>
      </section>
      <p className="text-sm text-primary/75">
        Período {m.desde} a {m.hasta} · generado {formatFechaHora(m.generadoEn)}
      </p>
    </div>
  );
}
