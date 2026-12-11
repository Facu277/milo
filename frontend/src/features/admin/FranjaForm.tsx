import { useState, type FormEvent } from 'react';
import { aApiError } from '../../api/errors';
import type { AgendaFranja, AgendaFranjaRequest, ServicioAsignado } from '../../api/types';
import { Alert } from '../../components/ui/Alert';
import { Button } from '../../components/ui/Button';
import { ErrorAlert } from '../../components/ui/Estados';
import { Input, Select } from '../../components/ui/Field';
import { DIAS_SEMANA, formatHora } from '../../lib/format';

/**
 * Alta / edición de una franja de agenda (ADMIN o el propio prestador). Regla dual: si el
 * servicio tiene duración fija ({@code duracionMinutos != null}) la franja puede ser genérica;
 * en modo flexible el servicio y la duración personalizada son obligatorios.
 */
export function FranjaForm({
  servicios,
  inicial,
  flexible,
  onGuardar,
  guardando,
  error,
  onCancelar,
}: {
  servicios: ServicioAsignado[];
  inicial?: AgendaFranja | null;
  /** true si el negocio delega la duración en cada empleado. */
  flexible: boolean;
  onGuardar: (req: AgendaFranjaRequest) => void;
  guardando: boolean;
  error: unknown;
  onCancelar: () => void;
}) {
  const [form, setForm] = useState({
    servicioId: inicial?.servicioId ?? '',
    diaSemana: String(inicial?.diaSemana ?? 1),
    horaInicio: inicial ? formatHora(inicial.horaInicio) : '09:00',
    horaFin: inicial ? formatHora(inicial.horaFin) : '18:00',
    intervaloMinutos: String(inicial?.intervaloMinutos ?? 0),
    duracionPersonalizadaMinutos: inicial?.duracionPersonalizadaMinutos ? String(inicial.duracionPersonalizadaMinutos) : '',
  });
  const [errorLocal, setErrorLocal] = useState<string>();
  const e = error ? aApiError(error) : null;
  const set = (c: keyof typeof form) => (ev: React.ChangeEvent<HTMLInputElement | HTMLSelectElement>) => setForm((f) => ({ ...f, [c]: ev.target.value }));

  const submit = (ev: FormEvent) => {
    ev.preventDefault();
    if (form.horaFin <= form.horaInicio) {
      setErrorLocal('La hora de fin tiene que ser posterior a la de inicio.');
      return;
    }
    if (flexible && (!form.servicioId || !form.duracionPersonalizadaMinutos)) {
      setErrorLocal('En modo flexible indicá el servicio y cuántos minutos te lleva.');
      return;
    }
    setErrorLocal(undefined);
    onGuardar({
      servicioId: form.servicioId || null,
      diaSemana: Number(form.diaSemana),
      horaInicio: form.horaInicio,
      horaFin: form.horaFin,
      intervaloMinutos: Number(form.intervaloMinutos) || 0,
      duracionPersonalizadaMinutos: form.duracionPersonalizadaMinutos ? Number(form.duracionPersonalizadaMinutos) : null,
    });
  };

  return (
    <form onSubmit={submit} className="grid gap-4 sm:grid-cols-2" noValidate>
      {flexible ? (
        <div className="sm:col-span-2">
          <Alert tipo="info">El negocio usa duración flexible: cada franja corresponde a un servicio y vos definís cuánto dura.</Alert>
        </div>
      ) : null}
      <div className="sm:col-span-2">
        <Select etiqueta="Servicio" value={form.servicioId} onChange={set('servicioId')} required={flexible} error={e?.errorDe('servicioId')}>
          {!flexible && <option value="">Todos los servicios habilitados</option>}
          {flexible && <option value="">Elegí un servicio</option>}
          {servicios.map((s) => (
            <option key={s.servicioId} value={s.servicioId}>
              {s.nombre}
              {s.duracionMinutos ? ` (${s.duracionMinutos} min)` : ''}
            </option>
          ))}
        </Select>
      </div>
      <Select etiqueta="Día" value={form.diaSemana} onChange={set('diaSemana')} error={e?.errorDe('diaSemana')}>
        {DIAS_SEMANA.slice(1).map((d, i) => (
          <option key={d} value={i + 1}>
            {d}
          </option>
        ))}
      </Select>
      <Input etiqueta="Intervalo entre turnos (min)" type="number" min={0} max={240} value={form.intervaloMinutos} onChange={set('intervaloMinutos')} error={e?.errorDe('intervaloMinutos')} />
      <Input etiqueta="Desde" type="time" value={form.horaInicio} onChange={set('horaInicio')} required error={e?.errorDe('horaInicio')} />
      <Input etiqueta="Hasta" type="time" value={form.horaFin} onChange={set('horaFin')} required error={e?.errorDe('horaFin')} />
      <Input
        etiqueta="Duración personalizada (min)"
        type="number"
        min={1}
        max={720}
        value={form.duracionPersonalizadaMinutos}
        onChange={set('duracionPersonalizadaMinutos')}
        required={flexible}
        error={e?.errorDe('duracionPersonalizadaMinutos')}
        ayuda={flexible ? 'Obligatoria: el negocio delega la duración en el prestador.' : 'Se ignora: la duración la fija el admin en cada servicio.'}
        disabled={!flexible}
      />
      <div className="space-y-3 sm:col-span-2">
        {errorLocal && <Alert tipo="peligro">{errorLocal}</Alert>}
        <ErrorAlert error={error} />
        <div className="flex justify-end gap-2">
          <Button variante="secundario" onClick={onCancelar}>
            Cancelar
          </Button>
          <Button type="submit" cargando={guardando}>
            Guardar franja
          </Button>
        </div>
      </div>
    </form>
  );
}
