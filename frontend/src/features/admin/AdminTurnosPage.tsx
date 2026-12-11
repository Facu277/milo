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
        descripcion="Acá ves la agenda de todo el negocio. Filtrá por fecha, prestador o estado, y usá los botones de cada turno para iniciarlo, reasignarlo o cancelarlo."
        acciones={
          <Button variante="acento" onClick={() => setDialogo({ tipo: 'manual' })} icono={<CalendarPlus className="size-5" aria-hidden />}>
            Turno manual
          </Button>
        }
      />
      <Card className="mb-6 grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
        <h2 className="sr-only">Filtros</h2>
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
      <EstadoConsulta consulta={turnos} vacio={<Vacio titulo="No hay turnos con esos filtros.">Probá ampliar el rango de fechas o elegí “Todos” en prestador y estado.</Vacio>}>
        {(lista) => (
          <div className="md:overflow-x-auto md:rounded-card md:border md:border-borde md:bg-white md:shadow-card">
            <table role="table" className="tabla-apilada w-full text-md md:min-w-[64rem]">
              <thead role="rowgroup" className="bg-base text-left text-sm font-semibold text-primary/75">
                <tr role="row">
                  <th role="columnheader" scope="col" className="px-5 py-3">Fecha</th>
                  <th role="columnheader" scope="col" className="px-3 py-3">Servicio</th>
                  <th role="columnheader" scope="col" className="px-3 py-3">Prestador</th>
                  <th role="columnheader" scope="col" className="px-3 py-3">Cliente</th>
                  <th role="columnheader" scope="col" className="px-3 py-3">Estado</th>
                  <th role="columnheader" scope="col" className="px-3 py-3 text-right">Monto</th>
                  <th role="columnheader" scope="col" className="px-5 py-3 text-right">Acciones</th>
                </tr>
              </thead>
              <tbody role="rowgroup" className="divide-y divide-primary/10">
                {lista.map((t) => (
                  <tr role="row" key={t.id} className="align-top">
                    <td role="cell" className="px-5 py-4">
                      <p className="text-lg font-bold md:text-md">{formatFechaCorta(t.fecha)}</p>
                      <p className="text-sm text-primary/75">
                        {formatHora(t.horaInicio)}–{formatHora(t.horaFin)} · {t.codigoReserva}
                      </p>
                    </td>
                    <td role="cell" data-etiqueta="Servicio" className="px-3 py-4">{t.servicioNombre}</td>
                    <td role="cell" data-etiqueta="Prestador" className="px-3 py-4">{t.empleadoNombre}</td>
                    <td role="cell" data-etiqueta="Cliente" className="px-3 py-4">
                      <ClienteTurno turno={t} />
                    </td>
                    <td role="cell" data-etiqueta="Estado" className="px-3 py-4">
                      <EstadoTurnoBadge estado={t.estado} esperandoDecision={t.esperandoDecisionCliente} />
                      {t.esperandoDecisionCliente && <p className="mt-1 text-sm text-warning-strong">El cliente elige: reprogramar sin cargo o reembolso del 100 %</p>}
                      {t.estado === 'CANCELADO' && <p className="mt-1 text-sm text-primary/75">{t.reembolsado ? 'Reembolsado' : 'Sin reembolso'}</p>}
                    </td>
                    <td role="cell" data-etiqueta="Monto" className="px-3 py-4 text-right tabular-nums">
                      {formatARS(t.montoArs)}
                      {t.metodoPago && <p className="text-sm text-primary/75">{ETIQUETA_METODO_PAGO[t.metodoPago]}</p>}
                    </td>
                    <td role="cell" className="px-5 py-4">
                      <div className="flex flex-wrap justify-end gap-2">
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
          </div>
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
      <p className="text-md">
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
          <Button variante="acento" disabled={!empleadoId} cargando={accion.isPending} onClick={() => accion.mutate({ turnoId: turno.id, accion: 'reasignar', empleadoId }, { onSuccess: onCerrar })}>
            Reasignar
          </Button>
        </>
      }
    >
      <p className="text-md">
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
      <p className="text-md text-primary/75">Para clientes de tu cartera que ya pagaron por otro medio. El turno nace confirmado.</p>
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

