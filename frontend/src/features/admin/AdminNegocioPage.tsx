import { Save } from 'lucide-react';
import { useState, type FormEvent } from 'react';
import { useLocation } from 'react-router-dom';
import { useActualizarNegocio, useNegocioConfig } from '../../api/admin';
import { aApiError } from '../../api/errors';
import type { NegocioConfiguracion } from '../../api/types';
import { Alert } from '../../components/ui/Alert';
import { EstadoNegocioBadge } from '../../components/ui/Badge';
import { Button } from '../../components/ui/Button';
import { Card, PageHeader } from '../../components/ui/Card';
import { EstadoConsulta } from '../../components/ui/Estados';
import { Input, Textarea } from '../../components/ui/Field';
import { formatFechaHora } from '../../lib/format';

export function AdminNegocioPage() {
  const config = useNegocioConfig();
  const location = useLocation();
  const bienvenida = (location.state as { bienvenida?: boolean } | null)?.bienvenida;
  return (
    <div className="mx-auto max-w-4xl">
      <PageHeader titulo="Configuración del negocio" descripcion="Datos del local, cobro y regla de duración de los servicios." />
      {bienvenida && (
        <Alert tipo="exito" titulo="¡Tu negocio ya está en Milo!" className="mb-4">
          Próximos pasos: cargá tus servicios, sumá a tu equipo, habilitá qué servicio presta cada uno y configurá sus agendas.
        </Alert>
      )}
      <EstadoConsulta consulta={config}>{(c) => <FormNegocio key={c.id + c.createdAt} config={c} />}</EstadoConsulta>
    </div>
  );
}

const nulo = (s: string) => (s.trim() ? s.trim() : null);

function FormNegocio({ config }: { config: NegocioConfiguracion }) {
  const actualizar = useActualizarNegocio();
  const [form, setForm] = useState({
    descripcion: config.descripcion ?? '',
    direccionLocal: config.direccionLocal,
    telefono: config.telefono ?? '',
    email: config.email ?? '',
    cantidadEmpleados: String(config.cantidadEmpleados),
    cbu: config.cbu ?? '',
    cbuAlias: config.cbuAlias ?? '',
    mpPublicKey: config.mpPublicKey ?? '',
    duracionDefinidaPorAdmin: config.duracionDefinidaPorAdmin,
  });
  const [guardado, setGuardado] = useState(false);
  const e = actualizar.error ? aApiError(actualizar.error) : null;
  const set = (c: keyof typeof form) => (ev: React.ChangeEvent<HTMLInputElement | HTMLTextAreaElement>) => {
    setGuardado(false);
    setForm((f) => ({ ...f, [c]: ev.target.value }));
  };

  const submit = (ev: FormEvent) => {
    ev.preventDefault();
    actualizar.mutate(
      {
        descripcion: nulo(form.descripcion),
        direccionLocal: form.direccionLocal.trim(),
        telefono: nulo(form.telefono),
        email: nulo(form.email),
        cantidadEmpleados: Number(form.cantidadEmpleados),
        cbu: nulo(form.cbu),
        cbuAlias: nulo(form.cbuAlias),
        mpPublicKey: nulo(form.mpPublicKey),
        duracionDefinidaPorAdmin: form.duracionDefinidaPorAdmin,
      },
      { onSuccess: () => setGuardado(true) },
    );
  };

  return (
    <form onSubmit={submit} className="space-y-6" noValidate>
      <Card className="space-y-1 text-sm">
        <p className="text-lg font-semibold">{config.nombre}</p>
        <p className="text-primary/70">{config.rubro}</p>
        <p className="flex items-center gap-2">
          Estado: <EstadoNegocioBadge estado={config.estado} />
        </p>
        <p className="text-xs text-primary/70">
          Consentimiento Ley 25.326 otorgado el {formatFechaHora(config.fechaConsentimiento)} · alta {formatFechaHora(config.createdAt)}
        </p>
      </Card>
      <Card className="grid gap-4 sm:grid-cols-2">
        <h2 className="text-lg font-semibold sm:col-span-2">Local y contacto</h2>
        <div className="sm:col-span-2">
          <Input etiqueta="Dirección del local" required value={form.direccionLocal} onChange={set('direccionLocal')} error={e?.errorDe('direccionLocal')} ayuda="Todos los turnos se atienden acá (no hay servicio a domicilio)." />
        </div>
        <div className="sm:col-span-2">
          <Textarea etiqueta="Descripción" value={form.descripcion} onChange={set('descripcion')} maxLength={2000} error={e?.errorDe('descripcion')} />
        </div>
        <Input etiqueta="Teléfono" type="tel" value={form.telefono} onChange={set('telefono')} error={e?.errorDe('telefono')} />
        <Input etiqueta="Email" type="email" value={form.email} onChange={set('email')} error={e?.errorDe('email')} />
        <Input etiqueta="Cantidad de empleados" type="number" min={1} max={1000} value={form.cantidadEmpleados} onChange={set('cantidadEmpleados')} error={e?.errorDe('cantidadEmpleados')} />
      </Card>
      <Card className="grid gap-4 sm:grid-cols-2">
        <h2 className="text-lg font-semibold sm:col-span-2">Datos de cobro</h2>
        <Input etiqueta="CBU" inputMode="numeric" maxLength={22} value={form.cbu} onChange={set('cbu')} error={e?.errorDe('cbu')} ayuda="22 dígitos." />
        <Input etiqueta="Alias" value={form.cbuAlias} onChange={set('cbuAlias')} error={e?.errorDe('cbuAlias')} />
        <div className="sm:col-span-2">
          <Input etiqueta="Clave pública de Mercado Pago" value={form.mpPublicKey} onChange={set('mpPublicKey')} error={e?.errorDe('mpPublicKey')} ayuda="En el MVP el cobro es simulado." />
        </div>
      </Card>
      <Card className="space-y-3">
        <h2 className="text-lg font-semibold">Regla de duración</h2>
        <label className="flex items-start gap-3">
          <input
            type="checkbox"
            role="switch"
            aria-checked={form.duracionDefinidaPorAdmin}
            checked={form.duracionDefinidaPorAdmin}
            onChange={(ev) => {
              setGuardado(false);
              setForm((f) => ({ ...f, duracionDefinidaPorAdmin: ev.target.checked }));
            }}
            className="mt-1 size-5 accent-primary"
          />
          <span className="text-sm">
            <span className="block font-medium">{form.duracionDefinidaPorAdmin ? 'Duración fija por servicio (la definís vos)' : 'Duración flexible (la define cada empleado)'}</span>
            <span className="text-primary/70">
              {form.duracionDefinidaPorAdmin
                ? 'Cada servicio tiene una duración en minutos que vale para todo el equipo.'
                : 'Cada empleado define en su agenda cuántos minutos le lleva cada servicio.'}
            </span>
          </span>
        </label>
        {form.duracionDefinidaPorAdmin !== config.duracionDefinidaPorAdmin && (
          <Alert tipo="advertencia">Cambiar la regla afecta el cálculo de los horarios disponibles de ahora en más. Revisá servicios y agendas después de guardar.</Alert>
        )}
      </Card>
      {guardado && <Alert tipo="exito">Cambios guardados.</Alert>}
      {e && <Alert tipo="peligro">{e.message}</Alert>}
      <div className="flex justify-end">
        <Button type="submit" cargando={actualizar.isPending} icono={<Save className="size-4" aria-hidden />}>
          Guardar configuración
        </Button>
      </div>
    </form>
  );
}
