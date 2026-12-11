import { BellRing, ChevronLeft, ChevronRight, Eye, Mail, MailOpen, ShieldAlert } from 'lucide-react';
import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useNotificaciones, useSimularRecordatorio } from '../../api/notificaciones';
import type { AccionNotificacion, Notificacion, TipoNotificacion } from '../../api/types';
import { useAuth } from '../../auth/useAuth';
import { Alert } from '../../components/ui/Alert';
import { Badge } from '../../components/ui/Badge';
import { Button } from '../../components/ui/Button';
import { Card, PageHeader } from '../../components/ui/Card';
import { Cargando, ErrorAlert, Vacio } from '../../components/ui/Estados';
import { formatFechaHora } from '../../lib/format';
import { esRutaDeAccionValida } from '../../lib/reglas';
import { CuerpoEmail } from './CuerpoEmail';

const TIPO: Record<TipoNotificacion, { texto: string; tono: 'acento' | 'advertencia' | 'peligro' }> = {
  CONFIRMACION_TURNO: { texto: 'Confirmación', tono: 'acento' },
  RECORDATORIO_48HS: { texto: 'Recordatorio 48 hs', tono: 'advertencia' },
  CANCELACION_EMPLEADO: { texto: 'Imprevisto del prestador', tono: 'peligro' },
};

const VARIANTE_ACCION: Record<string, 'acento' | 'primario' | 'peligro-borde' | 'secundario'> = {
  VER_TURNO: 'secundario',
  REPROGRAMAR_TURNO: 'primario',
  CANCELAR_TURNO: 'peligro-borde',
  REPROGRAMAR_SIN_CARGO: 'acento',
  CANCELAR_CON_REEMBOLSO: 'peligro-borde',
};

/** Bandeja de emails simulados: CLIENTE (los suyos), ADMIN (su negocio), OWNER (auditoría). */
export function BandejaPage() {
  const { rol } = useAuth();
  const [pagina, setPagina] = useState(0);
  const [seleccionId, setSeleccionId] = useState<string | null>(null);
  const notificaciones = useNotificaciones(pagina);
  const auditoria = rol === 'OWNER';

  const lista = notificaciones.data?.contenido ?? [];
  const seleccionada = lista.find((n) => n.id === seleccionId) ?? lista[0] ?? null;

  return (
    <div className="space-y-4">
      <PageHeader
        titulo={auditoria ? 'Auditoría de emails simulados' : 'Bandeja de emails simulados'}
        descripcion={
          auditoria
            ? 'Volumen de notificaciones de toda la plataforma. Por privacidad ves el destinatario enmascarado y sin el contenido.'
            : rol === 'ADMIN'
              ? 'Emails que Milo envió a los clientes de tu negocio (simulación: no salen a Internet). Tocá uno de la lista para leerlo.'
              : 'Los emails que te envió Milo. Tocá uno de la lista para leerlo: sus botones funcionan como en un email real.'
        }
        acciones={rol === 'ADMIN' ? <SimularRecordatorio /> : undefined}
      />
      {auditoria && (
        <Alert tipo="info" titulo="Modo auditoría">
          El owner no accede a datos personales de los clientes de los negocios (Ley 25.326, arts. 4 y 10).
        </Alert>
      )}
      {notificaciones.isPending ? (
        <Cargando />
      ) : notificaciones.error ? (
        <ErrorAlert error={notificaciones.error} reintentar={() => void notificaciones.refetch()} />
      ) : lista.length === 0 ? (
        <Vacio titulo="No hay emails en la bandeja." icono={MailOpen}>
          Cuando se confirme, recuerde o cancele un turno, el email aparece acá.
        </Vacio>
      ) : (
        <div className="grid gap-5 lg:grid-cols-[24rem_minmax(0,1fr)]">
          <Card className="overflow-hidden p-0 sm:p-0">
            <ul aria-label="Emails" className="max-h-[36rem] divide-y divide-primary/10 overflow-y-auto">
              {lista.map((n) => {
                const activo = seleccionada?.id === n.id;
                return (
                  <li key={n.id}>
                    <button
                      type="button"
                      onClick={() => setSeleccionId(n.id)}
                      aria-current={activo ? 'true' : undefined}
                      className={`relative w-full px-4 py-4 text-left transition-colors ${activo ? 'bg-secondary/10 before:absolute before:inset-y-0 before:left-0 before:w-1 before:bg-secondary' : 'hover:bg-primary/5'}`}
                    >
                      <span className="flex items-center justify-between gap-2">
                        <Badge tono={TIPO[n.tipoEvento]?.tono ?? 'neutro'}>{TIPO[n.tipoEvento]?.texto ?? n.tipoEvento}</Badge>
                        <span className="text-xs text-primary/75">{formatFechaHora(n.enviadoAt)}</span>
                      </span>
                      <span className="mt-2 block truncate text-md font-semibold">{n.asunto}</span>
                      <span className="block truncate text-sm text-primary/75">
                        {n.destinatarioEmail} · {n.negocioNombre}
                      </span>
                    </button>
                  </li>
                );
              })}
            </ul>
            <div className="flex flex-wrap items-center justify-between gap-2 border-t border-borde px-3 py-2 text-sm">
              <Button variante="fantasma" tamanio="sm" disabled={pagina === 0} onClick={() => setPagina((p) => p - 1)} icono={<ChevronLeft className="size-4" aria-hidden />}>
                Anterior
              </Button>
              <span className="text-center text-sm text-primary/75" aria-live="polite">
                Página {(notificaciones.data?.pagina ?? 0) + 1} de {Math.max(1, notificaciones.data?.totalPaginas ?? 1)} · {notificaciones.data?.totalElementos ?? 0} emails
              </span>
              <Button variante="fantasma" tamanio="sm" disabled={pagina + 1 >= (notificaciones.data?.totalPaginas ?? 1)} onClick={() => setPagina((p) => p + 1)}>
                Siguiente <ChevronRight className="size-4" aria-hidden />
              </Button>
            </div>
          </Card>
          {seleccionada && <DetalleEmail n={seleccionada} puedeAccionar={rol === 'CLIENTE'} auditoria={auditoria} />}
        </div>
      )}
    </div>
  );
}

function DetalleEmail({ n, puedeAccionar, auditoria }: { n: Notificacion; puedeAccionar: boolean; auditoria: boolean }) {
  return (
    <Card className="min-w-0 space-y-4">
      <div>
        <h2 className="text-2xl font-bold">{n.asunto}</h2>
        <dl className="mt-2 grid gap-x-4 gap-y-1 text-md text-primary/80 sm:grid-cols-2">
          <div>
            <dt className="inline text-primary/70">Para: </dt>
            <dd className="inline">{n.destinatarioEmail}</dd>
          </div>
          <div>
            <dt className="inline text-primary/70">Enviado: </dt>
            <dd className="inline">{formatFechaHora(n.enviadoAt)}</dd>
          </div>
          <div>
            <dt className="inline text-primary/70">Negocio: </dt>
            <dd className="inline">{n.negocioNombre}</dd>
          </div>
          {n.codigoReserva && (
            <div>
              <dt className="inline text-primary/70">Reserva: </dt>
              <dd className="inline">{n.codigoReserva}</dd>
            </div>
          )}
        </dl>
      </div>
      {n.cuerpoHtml ? (
        <CuerpoEmail html={n.cuerpoHtml} titulo={n.asunto} />
      ) : (
        <Alert tipo="info" titulo={auditoria ? 'Contenido oculto en modo auditoría' : 'Sin contenido'}>
          <span className="inline-flex items-center gap-1">
            <ShieldAlert className="size-4" aria-hidden /> Solo se registran los metadatos del envío.
          </span>
        </Alert>
      )}
      {n.acciones.length > 0 && <AccionesEmail acciones={n.acciones} habilitadas={puedeAccionar} />}
    </Card>
  );
}

function AccionesEmail({ acciones, habilitadas }: { acciones: AccionNotificacion[]; habilitadas: boolean }) {
  const navigate = useNavigate();
  return (
    <div className="space-y-3 border-t border-borde pt-4">
      <p className="flex items-center gap-2 text-lg font-bold">
        <Mail className="size-5" aria-hidden /> Botones del email
      </p>
      {acciones.map((a) => a.advertencia && (
        <p key={`adv-${a.tipo}`} className="rounded-control bg-danger-suave px-4 py-3 text-md font-semibold text-danger-strong">
          {a.advertencia}
        </p>
      ))}
      <div className="flex flex-wrap gap-2">
        {acciones.map((a) => {
          const valida = esRutaDeAccionValida(a.ruta);
          return (
            <Button
              key={`${a.tipo}-${a.ruta}`}
              variante={VARIANTE_ACCION[a.tipo] ?? 'secundario'}
              disabled={!habilitadas || !valida}
              onClick={() => valida && navigate(a.ruta)}
              icono={a.tipo === 'VER_TURNO' ? <Eye className="size-4" aria-hidden /> : undefined}
            >
              {a.etiqueta}
            </Button>
          );
        })}
      </div>
      {!habilitadas && <p className="text-sm text-primary/75">Solo el cliente destinatario puede usar estos botones desde su cuenta.</p>}
    </div>
  );
}

function SimularRecordatorio() {
  const simular = useSimularRecordatorio();
  return (
    <div className="flex flex-col items-end gap-2">
      <Button variante="primario" onClick={() => simular.mutate(undefined)} cargando={simular.isPending} icono={<BellRing className="size-4" aria-hidden />}>
        Simular disparo recordatorio 48 hs
      </Button>
      {/* La región vive desde el inicio: si se inserta junto con el texto, NVDA/JAWS pueden no anunciarlo. */}
      <p role="status" className="max-w-sm text-right text-sm text-primary/75">
        {simular.data &&
          `Ventana evaluada: ${simular.data.candidatos} candidatos · ${simular.data.enviados} enviados · ${simular.data.omitidos} ya tenían recordatorio.`}
      </p>
      {simular.error ? <ErrorAlert error={simular.error} /> : null}
    </div>
  );
}
