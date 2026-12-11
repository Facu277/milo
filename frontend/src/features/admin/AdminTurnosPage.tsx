import { BellRing, CalendarPlus, CheckCheck, Play, Repeat, XCircle } from 'lucide-react';
import { useState } from 'react';
import { useAccionTurnoAdmin, useAdminEmpleados, useAdminServicios, useAdminTurnos, useCartera, useCrearTurnoManual, type FiltroTurnosAdmin } from '../../api/admin';
import { useAuth } from '../../auth/useAuth';
import { useDisponibilidad } from '../../api/publico';
import { useSimularRecordatorio } from '../../api/notificaciones';
import { ESTADOS_TURNO, type MetodoPago, type Turno } from '../../api/types';
import { Alert } from '../../components/ui/Alert';
import { EstadoTurnoBadge } from '../../components/ui/Badge';
import { Button } from '../../components/ui/Button';
import { Card, PageHeader } from '../../components/ui/Card';
import { Cargando, ErrorAlert, EstadoConsulta, Vacio } from '../../components/ui/Estados';
import { Input, Select, Textarea } from '../../components/ui/Field';
import { Modal } from '../../components/ui/Modal';
import { ETIQUETA_ESTADO, ETIQUETA_METODO_PAGO, formatARS, formatFechaCorta, formatHora, hoyArgentina, sumarDias } from '../../lib/format';
import { ClienteTurno } from './ClienteTurno';

type Dialogo = { tipo: 'cancelar' | 'reasignar'; turno: Turno } | { tipo: 'manual' } | null;

export function AdminTurnosPage() {
  const [filtro, setFiltro] = useState<FiltroTurnosAdmin>(() => {
    const hoy = hoyArgentina();
    return { desde: hoy, hasta: sumarDias(hoy, 7) };
  });
  const turnos = useAdminTurnos(filtro);
  const empleados = useAdminEmpleados();
  const accion = useAccionTurnoAdmin();
  const recordatorio = useSimularRecordatorio();
  const [dialogo, setDialogo] = useState<Dialogo>(null);
  const [aviso, setAviso] = useState<string | null>(null);

  const set = (c: keyof FiltroTurnosAdmin) => (e: React.ChangeEvent<HTMLInputElement | HTMLSelectElement>) =>
    setFiltro((f) => ({ ...f, [c]: e.target.value || undefined }));

  const enviarRecordatorio = (t: Turno) =>
    recordatorio.mutate(t.id, {
      onSuccess: (r) => setAviso(r.enviados > 0 ? `Recordatorio de 48 hs enviado para ${t.codigoReserva}.` : `${t.codigoReserva} ya tenía su recordatorio (no se duplica).`),
    });

  return (
    <div>
      <PageHeader
        titulo="Turnos del negocio"
        descripcion="Agenda global: creá turnos manuales, reasigná prestadores y gestioná estados."
        acciones={
          <Button variante="acento" onClick={() => setDialogo({ tipo: 'manual' })} icono={<CalendarPlus className="size-4" aria-hidden />}>
            Turno manual
          </Button>
        }
      />
      <Card className="mb-4 grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
        <Input etiqueta="Desde" type="date" value={filtro.desde ?? ''} onChange={set('desde')} />
        <Input etiqueta="Hasta" type="date" value={filtro.hasta ?? ''} min={filtro.desde} onChange={set('hasta')} />
        <Select etiqueta="Prestador" value={filtro.empleadoId ?? ''} onChange={set('empleadoId')}>
          <option value="">Todos</option>
          {empleados.data?.map((e) => (
            <option key={e.id} value={e.id}>
              {e.nombreCompleto}
            </option>
          ))}
        </Select>
        <Select etiqueta="Estado" value={filtro.estado ?? ''} onChange={set('estado')}>
          <option value="">Todos</option>
          {ESTADOS_TURNO.map((s) => (
            <option key={s} value={s}>
              {ETIQUETA_ESTADO[s]}
            </option>
          ))}
        </Select>
      </Card>
      {aviso && (
        <Alert tipo="exito" className="mb-4">
          {aviso}
        </Alert>
      )}
      <ErrorAlert error={accion.error ?? recordatorio.error} className="mb-4" />
      <EstadoConsulta consulta={turnos} vacio={<Vacio titulo="No hay turnos con esos filtros." />}>
        {(lista) => (
          <Card className="overflow-x-auto p-0">
            <table className="w-full min-w-[60rem] text-sm">
              <thead className="bg-primary/5 text-left text-xs uppercase text-primary/70">
                <tr>
                  <th scope="col" className="px-4 py-2">Fecha</th>
                  <th scope="col">Servicio</th>
                  <th scope="col">Prestador</th>
                  <th scope="col">Cliente</th>
                  <th scope="col">Estado</th>
                  <th scope="col" className="text-right">Monto</th>
                  <th scope="col" className="px-4 text-right">Acciones</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-primary/10">
                {lista.map((t) => (
                  <tr key={t.id} className="align-top">
                    <td className="px-4 py-3">
                      <p className="font-medium">{formatFechaCorta(t.fecha)}</p>
                      <p className="text-xs text-primary/60">
                        {formatHora(t.horaInicio)}–{formatHora(t.horaFin)} · {t.codigoReserva}
                      </p>
                    </td>
                    <td className="py-3">{t.servicioNombre}</td>
                    <td className="py-3">{t.empleadoNombre}</td>
                    <td className="py-3">
                      <ClienteTurno turno={t} />
                    </td>
                    <td className="py-3">
                      <EstadoTurnoBadge estado={t.estado} esperandoDecision={t.esperandoDecisionCliente} />
                      {t.esperandoDecisionCliente && <p className="mt-1 text-xs text-warning-strong">El cliente elige: reprogramar sin cargo o reembolso del 100 %</p>}
                      {t.estado === 'CANCELADO' && <p className="mt-1 text-xs text-primary/60">{t.reembolsado ? 'Reembolsado' : 'Sin reembolso'}</p>}
                    </td>
                    <td className="py-3 text-right tabular-nums">
                      {formatARS(t.montoArs)}
                      {t.metodoPago && <p className="text-xs text-primary/60">{ETIQUETA_METODO_PAGO[t.metodoPago]}</p>}
                    </td>
                    <td className="px-4 py-3">
                      <div className="flex flex-wrap justify-end gap-1">
                        {t.estado === 'CONFIRMADO' && !t.esperandoDecisionCliente && (
                          <>
                            <Button tamanio="sm" variante="secundario" disabled={accion.isPending} onClick={() => accion.mutate({ turnoId: t.id, accion: 'en-curso' })} icono={<Play className="size-4" aria-hidden />}>
                              Iniciar
                            </Button>
                            <Button tamanio="sm" variante="secundario" onClick={() => setDialogo({ tipo: 'reasignar', turno: t })} icono={<Repeat className="size-4" aria-hidden />}>
                              Reasignar
                            </Button>
                            <Button tamanio="sm" variante="secundario" disabled={recordatorio.isPending} onClick={() => enviarRecordatorio(t)} icono={<BellRing className="size-4" aria-hidden />}>
                              Recordatorio 48 hs
                            </Button>
                            <Button tamanio="sm" variante="peligro-borde" onClick={() => setDialogo({ tipo: 'cancelar', turno: t })} icono={<XCircle className="size-4" aria-hidden />}>
                              Cancelar
                            </Button>
                          </>
                        )}
                        {t.estado === 'EN_CURSO' && (
                          <Button tamanio="sm" variante="acento" disabled={accion.isPending} onClick={() => accion.mutate({ turnoId: t.id, accion: 'finalizar' })} icono={<CheckCheck className="size-4" aria-hidden />}>
                            Finalizar
                          </Button>
                        )}
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </Card>
        )}
      </EstadoConsulta>
      {dialogo?.tipo === 'cancelar' && <CancelarTurnoAdmin turno={dialogo.turno} onCerrar={() => setDialogo(null)} />}
      {dialogo?.tipo === 'reasignar' && <ReasignarTurno turno={dialogo.turno} onCerrar={() => setDialogo(null)} />}
      {dialogo?.tipo === 'manual' && <TurnoManualModal onCerrar={() => setDialogo(null)} />}
    </div>
  );
}

function CancelarTurnoAdmin({ turno, onCerrar }: { turno: Turno; onCerrar: () => void }) {
  const accion = useAccionTurnoAdmin();
  const [motivo, setMotivo] = useState('');
  return (
    <Modal
      abierto
      tono="peligro"
      titulo={`Cancelar ${turno.codigoReserva}`}
      onCerrar={onCerrar}
      pie={
        <>
          <Button variante="secundario" onClick={onCerrar}>
            Volver
          </Button>
          <Button variante="peligro" disabled={!motivo.trim()} cargando={accion.isPending} onClick={() => accion.mutate({ turnoId: turno.id, accion: 'cancelar', motivo: motivo.trim() }, { onSuccess: onCerrar })}>
            Cancelar turno
          </Button>
        </>
      }
    >
      <p className="text-sm">
        Es una cancelación del negocio: el cliente recibe un email para elegir entre <strong>reprogramar sin cargo</strong> o <strong>cancelar con reembolso del 100 %</strong> ({formatARS(turno.montoArs)}).
      </p>
      <Textarea etiqueta="Motivo (obligatorio, lo verá el cliente)" required value={motivo} onChange={(e) => setMotivo(e.target.value)} maxLength={1000} />
      <ErrorAlert error={accion.error} />
    </Modal>
  );
}

function ReasignarTurno({ turno, onCerrar }: { turno: Turno; onCerrar: () => void }) {
  const accion = useAccionTurnoAdmin();
  const empleados = useAdminEmpleados();
  const candidatos = (empleados.data ?? []).filter((e) => e.activo && e.id !== turno.empleadoId && e.servicios.some((s) => s.servicioId === turno.servicioId));
  const [empleadoId, setEmpleadoId] = useState('');
  return (
    <Modal
      abierto
      titulo={`Reasignar ${turno.codigoReserva}`}
      onCerrar={onCerrar}
      pie={
        <>
          <Button variante="secundario" onClick={onCerrar}>
            Cancelar
          </Button>
          <Button disabled={!empleadoId} cargando={accion.isPending} onClick={() => accion.mutate({ turnoId: turno.id, accion: 'reasignar', empleadoId }, { onSuccess: onCerrar })}>
            Reasignar
          </Button>
        </>
      }
    >
      <p className="text-sm">
        Mismo día y horario ({formatFechaCorta(turno.fecha)} {formatHora(turno.horaInicio)} hs), otro prestador habilitado para “{turno.servicioNombre}”.
      </p>
      {empleados.isPending ? (
        <Cargando />
      ) : candidatos.length === 0 ? (
        <Alert tipo="info">No hay otros prestadores activos habilitados para este servicio.</Alert>
      ) : (
        <Select etiqueta="Nuevo prestador" value={empleadoId} onChange={(e) => setEmpleadoId(e.target.value)}>
          <option value="">Elegí un prestador</option>
          {candidatos.map((e) => (
            <option key={e.id} value={e.id}>
              {e.nombreCompleto}
            </option>
          ))}
        </Select>
      )}
      <ErrorAlert error={accion.error} />
    </Modal>
  );
}

function TurnoManualModal({ onCerrar }: { onCerrar: () => void }) {
  const { usuario } = useAuth();
  const cartera = useCartera();
  const servicios = useAdminServicios();
  const empleados = useAdminEmpleados();
  const crear = useCrearTurnoManual();
  const [form, setForm] = useState({ clienteId: '', servicioId: '', empleadoId: '', fecha: hoyArgentina(), hora: '', metodoPago: 'MERCADO_PAGO' as MetodoPago });
  const disponibilidad = useDisponibilidad(usuario?.negocioId ?? undefined, form.servicioId || null, form.servicioId ? form.fecha : null, form.empleadoId || null);
  const set = (c: keyof typeof form) => (e: React.ChangeEvent<HTMLInputElement | HTMLSelectElement>) =>
    setForm((f) => ({ ...f, [c]: e.target.value, ...(c !== 'hora' && c !== 'metodoPago' && c !== 'clienteId' ? { hora: '' } : {}) }));
  const prestadores = (empleados.data ?? []).filter((e) => e.activo && e.servicios.some((s) => s.servicioId === form.servicioId));
  const horarios = [...new Map((disponibilidad.data?.slots ?? []).map((s) => [s.horaInicio, s])).values()];
  const clientes = (cartera.data ?? []).filter((c) => !c.anonimizado);

  const guardar = () =>
    crear.mutate(
      {
        clienteId: form.clienteId,
        servicioId: form.servicioId,
        empleadoId: form.empleadoId || null,
        fecha: form.fecha,
        horaInicio: formatHora(form.hora),
        metodoPago: form.metodoPago,
      },
      { onSuccess: onCerrar },
    );

  return (
    <Modal
      abierto
      titulo="Nuevo turno manual"
      onCerrar={onCerrar}
      pie={
        <>
          <Button variante="secundario" onClick={onCerrar}>
            Cancelar
          </Button>
          <Button variante="acento" disabled={!form.clienteId || !form.servicioId || !form.hora} cargando={crear.isPending} onClick={guardar}>
            Crear turno confirmado
          </Button>
        </>
      }
    >
      <p className="text-sm text-primary/70">Para clientes de tu cartera que ya pagaron por otro medio. El turno nace confirmado.</p>
      <Select etiqueta="Cliente" required value={form.clienteId} onChange={set('clienteId')}>
        <option value="">{cartera.isPending ? 'Cargando cartera…' : 'Elegí un cliente'}</option>
        {clientes.map((c) => (
          <option key={c.clienteId} value={c.clienteId}>
            {c.nombreCompleto}
            {c.email ? ` (${c.email})` : ''}
          </option>
        ))}
      </Select>
      {cartera.data && clientes.length === 0 && <Alert tipo="info">Tu cartera está vacía: los clientes se suman al confirmar su primer turno online.</Alert>}
      <Select etiqueta="Servicio" required value={form.servicioId} onChange={set('servicioId')}>
        <option value="">Elegí un servicio</option>
        {(servicios.data ?? [])
          .filter((s) => s.activo)
          .map((s) => (
            <option key={s.id} value={s.id}>
              {s.nombre} · {formatARS(s.montoArs)}
            </option>
          ))}
      </Select>
      <Select etiqueta="Prestador" value={form.empleadoId} onChange={set('empleadoId')} disabled={!form.servicioId}>
        <option value="">Cualquiera disponible</option>
        {prestadores.map((e) => (
          <option key={e.id} value={e.id}>
            {e.nombreCompleto}
          </option>
        ))}
      </Select>
      <Input etiqueta="Fecha" type="date" min={hoyArgentina()} value={form.fecha} onChange={set('fecha')} />
      {form.servicioId &&
        (disponibilidad.isPending ? (
          <Cargando texto="Buscando horarios…" />
        ) : disponibilidad.error ? (
          <ErrorAlert error={disponibilidad.error} />
        ) : (
          <Select etiqueta="Horario libre" required value={form.hora} onChange={set('hora')}>
            <option value="">{horarios.length ? 'Elegí un horario' : 'Sin horarios libres ese día'}</option>
            {horarios.map((s) => (
              <option key={s.horaInicio} value={s.horaInicio}>
                {formatHora(s.horaInicio)} hs{form.empleadoId ? '' : ` (p. ej. ${s.empleadoNombre})`}
              </option>
            ))}
          </Select>
        ))}
      <Select etiqueta="Medio de pago" value={form.metodoPago} onChange={set('metodoPago')}>
        <option value="MERCADO_PAGO">Mercado Pago</option>
        <option value="TRANSFERENCIA">Transferencia bancaria</option>
      </Select>
      <ErrorAlert error={crear.error} />
    </Modal>
  );
}

