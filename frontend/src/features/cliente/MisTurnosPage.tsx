import { CalendarPlus, MapPin } from 'lucide-react';
import { Link } from 'react-router-dom';
import { useMisTurnos } from '../../api/cliente';
import type { Turno } from '../../api/types';
import { EstadoTurnoBadge } from '../../components/ui/Badge';
import { clasesBoton } from '../../components/ui/clases';
import { Card, PageHeader } from '../../components/ui/Card';
import { EstadoConsulta, Vacio } from '../../components/ui/Estados';
import { formatARS, formatFechaLarga, formatHora, hoyArgentina, capitalizar } from '../../lib/format';
import { AccionesTurnoCliente, PoliticaCancelacion } from './AccionesTurnoCliente';

const ACTIVOS = new Set(['PENDIENTE_PAGO', 'CONFIRMADO', 'EN_CURSO']);

function clasificar(turnos: Turno[]) {
  const hoy = hoyArgentina();
  const ordenAsc = (a: Turno, b: Turno) => `${a.fecha}${a.horaInicio}`.localeCompare(`${b.fecha}${b.horaInicio}`);
  const atencion = turnos.filter((t) => t.esperandoDecisionCliente);
  const proximos = turnos.filter((t) => !t.esperandoDecisionCliente && ACTIVOS.has(t.estado) && t.fecha >= hoy).sort(ordenAsc);
  const usados = new Set([...atencion, ...proximos].map((t) => t.id));
  const historial = turnos.filter((t) => !usados.has(t.id)).sort((a, b) => ordenAsc(b, a));
  return { atencion, proximos, historial };
}

export function MisTurnosPage() {
  const turnos = useMisTurnos();
  return (
    <div className="space-y-6">
      <PageHeader
        titulo="Mis turnos"
        descripcion="Tus reservas en todos los negocios de Milo."
        acciones={
          <Link to="/" className={clasesBoton('acento')}>
            <CalendarPlus className="size-4" aria-hidden /> Reservar otro turno
          </Link>
        }
      />
      <PoliticaCancelacion />
      <EstadoConsulta
        consulta={turnos}
        vacio={
          <Vacio titulo="Todavía no tenés turnos.">
            <Link to="/" className="font-medium text-secondary-strong underline">
              Reservá el primero
            </Link>
          </Vacio>
        }
      >
        {(lista) => {
          const { atencion, proximos, historial } = clasificar(lista);
          return (
            <div className="space-y-8">
              {atencion.length > 0 && <Seccion titulo="Requieren tu decisión" turnos={atencion} />}
              <Seccion titulo="Próximos" turnos={proximos} vacio="No tenés turnos próximos." />
              {historial.length > 0 && <Seccion titulo="Historial" turnos={historial} />}
            </div>
          );
        }}
      </EstadoConsulta>
    </div>
  );
}

function Seccion({ titulo, turnos, vacio }: { titulo: string; turnos: Turno[]; vacio?: string }) {
  return (
    <section aria-label={titulo}>
      <h2 className="mb-3 text-lg font-semibold">{titulo}</h2>
      {turnos.length === 0 ? (
        <p className="text-sm text-primary/70">{vacio}</p>
      ) : (
        <ul className="grid gap-3 md:grid-cols-2">
          {turnos.map((t) => (
            <li key={t.id}>
              <TarjetaTurno turno={t} />
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}

function TarjetaTurno({ turno }: { turno: Turno }) {
  return (
    <Card className={`h-full space-y-3 ${turno.esperandoDecisionCliente ? 'border-warning' : ''}`}>
      <div className="flex items-start justify-between gap-2">
        <div className="min-w-0">
          <p className="font-semibold">{turno.servicioNombre}</p>
          <p className="text-sm text-primary/70">
            {turno.negocioNombre} · con {turno.empleadoNombre}
          </p>
        </div>
        <EstadoTurnoBadge estado={turno.estado} esperandoDecision={turno.esperandoDecisionCliente} />
      </div>
      <p className="text-sm">
        {capitalizar(formatFechaLarga(turno.fecha))} · {formatHora(turno.horaInicio)} hs ·{' '}
        <strong>{formatARS(turno.montoArs)}</strong>
      </p>
      <p className="flex items-start gap-1 text-xs text-primary/70">
        <MapPin className="mt-0.5 size-3.5 shrink-0" aria-hidden />
        {turno.lugar}
      </p>
      <p className="text-xs text-primary/70">Código {turno.codigoReserva}</p>
      <AccionesTurnoCliente turno={turno} />
    </Card>
  );
}
