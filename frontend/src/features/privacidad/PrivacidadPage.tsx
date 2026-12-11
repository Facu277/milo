import { useQueryClient } from '@tanstack/react-query';
import { Download, PencilLine, ShieldCheck, Trash2 } from 'lucide-react';
import { useState, type FormEvent } from 'react';
import { useNavigate } from 'react-router-dom';
import { useExportarDatos, useRectificar, useSuprimir } from '../../api/cliente';
import { aApiError, CODIGO_PASSWORD_INCORRECTA } from '../../api/errors';
import type { DatosPersonales, ExportacionDatos } from '../../api/types';
import { sessionStore } from '../../auth/session';
import { Alert } from '../../components/ui/Alert';
import { Button } from '../../components/ui/Button';
import { Card, PageHeader } from '../../components/ui/Card';
import { Cargando, ErrorAlert } from '../../components/ui/Estados';
import { Checkbox, Input } from '../../components/ui/Field';
import { ClausulaAaip } from '../../components/ui/Legal';
import { Modal } from '../../components/ui/Modal';
import { formatFechaHora } from '../../lib/format';
import { armarRectificacion } from './rectificacion';

/** Derechos ARCO del cliente (Ley 25.326 arts. 14 y 16): acceso/exportación, rectificación y supresión. */
export function PrivacidadPage() {
  const exportacion = useExportarDatos(true);

  return (
    <div className="mx-auto max-w-4xl space-y-6">
      <PageHeader titulo="Mis datos y privacidad" descripcion="Acá ves todo lo que guardamos sobre vos. Podés descargarlo, corregirlo o pedir que lo borremos (Ley N.º 25.326)." />
      {exportacion.isPending ? (
        <Cargando texto="Cargando tus datos…" />
      ) : exportacion.error || !exportacion.data ? (
        <ErrorAlert error={exportacion.error} reintentar={() => void exportacion.refetch()} />
      ) : (
        <>
          <SeccionAcceso datos={exportacion.data} />
          <SeccionRectificar titular={exportacion.data.titular} />
          <SeccionSuprimir />
        </>
      )}
      <ClausulaAaip />
    </div>
  );
}

function descargarJson(datos: ExportacionDatos) {
  const blob = new Blob([JSON.stringify(datos, null, 2)], { type: 'application/json' });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = `milo-mis-datos-${datos.generadoEn.slice(0, 10)}.json`;
  document.body.appendChild(a);
  a.click();
  a.remove();
  URL.revokeObjectURL(url);
}

function SeccionAcceso({ datos }: { datos: ExportacionDatos }) {
  const t = datos.titular;
  return (
    <Card>
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <h2 className="flex items-center gap-3 text-2xl font-bold">
            <span aria-hidden className="flex size-10 items-center justify-center rounded-full bg-accent/15"><ShieldCheck className="size-5 text-accent-strong" /></span> Acceso a tus datos
          </h2>
          <p className="mt-1 text-md text-primary/75">Todo lo que Milo y los negocios guardan sobre vos. Generado el {formatFechaHora(datos.generadoEn)}.</p>
        </div>
        <Button variante="primario" onClick={() => descargarJson(datos)} icono={<Download className="size-4" aria-hidden />}>
          Exportar (JSON)
        </Button>
      </div>
      <dl className="mt-5 grid gap-4 text-md sm:grid-cols-2">
        <Dato etiqueta="Nombre completo" valor={t.nombreCompleto} />
        <Dato etiqueta="Email" valor={t.email} />
        <Dato etiqueta="Teléfono" valor={t.telefono} />
        <Dato etiqueta="DNI" valor={t.dni ?? 'No informado'} />
        <Dato etiqueta="Consentimiento Ley 25.326" valor={t.aceptoLey25326 ? `Aceptado el ${formatFechaHora(t.fechaConsentimiento)}` : 'No registrado'} />
        <Dato etiqueta="Alta de la cuenta" valor={formatFechaHora(t.fechaAlta)} />
        <Dato etiqueta="Turnos registrados" valor={String(datos.turnos.length)} />
        <Dato etiqueta="Emails recibidos" valor={String(datos.notificaciones.length)} />
      </dl>
      <h3 className="mt-6 text-lg font-bold">Negocios que tienen tus datos y sus notas internas</h3>
      {datos.negociosVinculados.length === 0 ? (
        <p className="mt-1 text-md text-primary/75">Ningún negocio te tiene en su cartera todavía (el vínculo nace con tu primer turno confirmado).</p>
      ) : (
        <ul className="mt-3 divide-y divide-primary/10 rounded-control border border-borde">
          {datos.negociosVinculados.map((v) => (
            <li key={v.negocioId} className="p-4 text-md">
              <p className="font-semibold">{v.negocioNombre}</p>
              <p className="text-sm text-primary/75">Primer turno: {formatFechaHora(v.primerTurnoAt)}</p>
              <p className="mt-1">
                <span className="text-primary/70">Notas internas: </span>
                {v.notasInternas ? <span className="whitespace-pre-wrap">{v.notasInternas}</span> : <em className="text-primary/70">sin notas</em>}
              </p>
            </li>
          ))}
        </ul>
      )}
      {datos.aclaraciones.length > 0 && (
        <details className="mt-5 text-md">
          <summary className="min-h-11 cursor-pointer py-2 font-semibold text-secondary-strong">Aclaraciones sobre la exportación</summary>
          <ul className="mt-2 list-disc space-y-1 pl-5 text-primary/80">
            {datos.aclaraciones.map((a) => (
              <li key={a}>{a}</li>
            ))}
          </ul>
        </details>
      )}
    </Card>
  );
}

function Dato({ etiqueta, valor }: { etiqueta: string; valor: string }) {
  return (
    <div>
      <dt className="text-sm font-semibold text-primary/75">{etiqueta}</dt>
      <dd className="font-semibold break-words">{valor}</dd>
    </div>
  );
}

function SeccionRectificar({ titular }: { titular: DatosPersonales }) {
  const rectificar = useRectificar();
  const [form, setForm] = useState({
    nombreCompleto: titular.nombreCompleto,
    telefono: titular.telefono,
    email: titular.email,
    dni: titular.dni ?? '',
    passwordActual: '',
  });
  const [resultado, setResultado] = useState<string | null>(null);
  const [sinCambios, setSinCambios] = useState(false);
  const cambiaEmail = form.email.trim().toLowerCase() !== titular.email.toLowerCase();
  const error = rectificar.error ? aApiError(rectificar.error) : null;
  const errorPassword =
    error?.codigo === CODIGO_PASSWORD_INCORRECTA || error?.codigo === 'PASSWORD_ACTUAL_REQUERIDA' ? error.message : error?.errorDe('passwordActual');

  const set = (c: keyof typeof form) => (e: React.ChangeEvent<HTMLInputElement>) => setForm((f) => ({ ...f, [c]: e.target.value }));

  const onSubmit = (e: FormEvent) => {
    e.preventDefault();
    setResultado(null);
    const req = armarRectificacion(titular, form);
    const hayCambios = (['nombreCompleto', 'telefono', 'email', 'dni'] as const).some((k) => k in req);
    if (!hayCambios) {
      setSinCambios(true);
      return;
    }
    setSinCambios(false);
    rectificar.mutate(req, {
      onSuccess: (r) => {
        if (r.nuevaSesion) {
          // El token anterior dejó de valer: se reemplaza en memoria por el nuevo.
          sessionStore.iniciar(r.nuevaSesion);
        }
        setForm((f) => ({ ...f, passwordActual: '' }));
        setResultado(
          r.camposModificados.length === 0
            ? 'No había cambios para guardar.'
            : `Actualizamos: ${r.camposModificados.join(', ')}.${r.emailModificado ? ' Tu email de acceso cambió: usalo la próxima vez que ingreses.' : ''}`,
        );
      },
    });
  };

  return (
    <Card>
      <h2 className="flex items-center gap-3 text-2xl font-bold">
        <span aria-hidden className="flex size-10 items-center justify-center rounded-full bg-secondary/15"><PencilLine className="size-5 text-secondary-strong" /></span> Rectificar mis datos
      </h2>
      <p className="mt-1 text-md text-primary/75">Cambiá lo que necesites y tocá “Guardar cambios”.</p>
      <form onSubmit={onSubmit} className="mt-5 grid gap-5 sm:grid-cols-2" noValidate>
        <Input etiqueta="Nombre completo" value={form.nombreCompleto} onChange={set('nombreCompleto')} error={error?.errorDe('nombreCompleto')} maxLength={150} />
        <Input etiqueta="Teléfono" type="tel" value={form.telefono} onChange={set('telefono')} error={error?.errorDe('telefono')} />
        <Input etiqueta="Email" type="email" value={form.email} onChange={set('email')} error={error?.errorDe('email')} ayuda="Es tu usuario para ingresar." />
        <Input etiqueta="DNI" inputMode="numeric" maxLength={8} value={form.dni} onChange={set('dni')} error={error?.errorDe('dni')} ayuda="7 u 8 dígitos sin puntos. Dejalo vacío para quitarlo." />
        {cambiaEmail && (
          <div className="sm:col-span-2">
            <Input
              etiqueta="Contraseña actual"
              type="password"
              autoComplete="current-password"
              required
              value={form.passwordActual}
              onChange={set('passwordActual')}
              error={errorPassword}
              ayuda="Para cambiar el email (tu credencial de acceso) necesitamos confirmar que sos vos."
            />
          </div>
        )}
        <div className="space-y-3 sm:col-span-2">
          {sinCambios && <Alert tipo="info">No modificaste ningún dato.</Alert>}
          {resultado && <Alert tipo="exito">{resultado}</Alert>}
          {error && !errorPassword && <ErrorAlert error={error} />}
          <Button type="submit" variante="primario" cargando={rectificar.isPending} textoCargando="Guardando…">
            Guardar cambios
          </Button>
        </div>
      </form>
    </Card>
  );
}

function SeccionSuprimir() {
  const [abierto, setAbierto] = useState(false);
  const [confirmo, setConfirmo] = useState(false);
  const [password, setPassword] = useState('');
  const suprimir = useSuprimir();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const error = suprimir.error ? aApiError(suprimir.error) : null;
  const errorPassword = error?.codigo === CODIGO_PASSWORD_INCORRECTA ? error.message : error?.errorDe('passwordActual');

  const cerrar = () => {
    setAbierto(false);
    setConfirmo(false);
    setPassword('');
    suprimir.reset();
  };

  const confirmar = () =>
    suprimir.mutate(
      { confirmo: true, passwordActual: password },
      {
        onSuccess: (r) => {
          navigate('/login', { replace: true, state: { mensajeSupresion: r.mensaje } });
          sessionStore.cerrar('cuenta-suprimida');
          queryClient.clear();
        },
      },
    );

  return (
    <Card className="border-danger/40">
      <h2 className="flex items-center gap-3 text-2xl font-bold text-danger-strong">
        <span aria-hidden className="flex size-10 items-center justify-center rounded-full bg-danger/10"><Trash2 className="size-5" /></span> Suprimir mis datos
      </h2>
      <p className="mt-2 text-md">
        Anonimizamos tu cuenta de forma <strong>irreversible</strong>: se borran tu nombre, email, teléfono, DNI y las notas internas de los negocios. Solo se conservan los registros contables
        disociados de los turnos abonados. No vas a poder volver a ingresar con esta cuenta.
      </p>
      <p className="mt-2 text-md text-primary/75">Si tenés turnos confirmados o en curso que aún no terminaron, primero cancelalos, reprogramalos o esperá a que finalicen.</p>
      <Button variante="peligro-borde" className="mt-4" onClick={() => setAbierto(true)} icono={<Trash2 className="size-4" aria-hidden />}>
        Solicitar supresión
      </Button>
      <Modal
        abierto={abierto}
        tono="peligro"
        titulo="Suprimir mis datos de forma irreversible"
        onCerrar={cerrar}
        pie={
          <>
            <Button variante="secundario" onClick={cerrar}>
              Cancelar
            </Button>
            <Button variante="peligro" disabled={!confirmo || !password} cargando={suprimir.isPending} onClick={confirmar}>
              Suprimir definitivamente
            </Button>
          </>
        }
      >
        <Alert tipo="peligro" titulo="Esta acción no se puede deshacer.">
          Tu cuenta quedará anonimizada y se cerrará la sesión.
        </Alert>
        <Checkbox checked={confirmo} onChange={(e) => setConfirmo(e.target.checked)} etiqueta="Confirmo expresamente que quiero suprimir mis datos personales de forma irreversible." />
        <Input etiqueta="Contraseña actual" type="password" autoComplete="current-password" required value={password} onChange={(e) => setPassword(e.target.value)} error={errorPassword} />
        {error && !errorPassword && <ErrorAlert error={error} />}
      </Modal>
    </Card>
  );
}
