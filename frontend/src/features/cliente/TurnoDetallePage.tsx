import { ArrowLeft, RotateCcw, XCircle } from 'lucide-react';
import { useState } from 'react';
import { Link, useLocation, useNavigate, useParams } from 'react-router-dom';
import { useCancelarConReembolso, useCancelarTurno, useMiTurno } from '../../api/cliente';
import type { Turno } from '../../api/types';
import { Alert } from '../../components/ui/Alert';
import { Button } from '../../components/ui/Button';
import { clasesBoton } from '../../components/ui/clases';
import { Card, PageHeader } from '../../components/ui/Card';
import { Cargando, ErrorAlert } from '../../components/ui/Estados';
import { Checkbox } from '../../components/ui/Field';
import { Modal } from '../../components/ui/Modal';
import { formatARS } from '../../lib/format';
import { AccionesTurnoCliente, PoliticaCancelacion } from './AccionesTurnoCliente';
import { ResumenTurno } from './ResumenTurno';

/** Advertencia textual de docs/03 §3 (email de recordatorio). */
export const ADVERTENCIA_NO_REEMBOLSO = 'Si cancelás este turno sin reprogramar, no se te devolverá el dinero abonado.';

/**
 * Detalle de un turno del cliente. Las rutas /cancelar y /cancelar-con-reembolso (a las que
 * llevan los botones de los emails) abren el diálogo de confirmación correspondiente.
 */
export function TurnoDetallePage({ accion = 'ver' }: { accion?: 'ver' | 'cancelar' | 'reembolso' }) {
  const { turnoId } = useParams();
  const navigate = useNavigate();
  const location = useLocation();
  const turno = useMiTurno(turnoId);
  const exito = (location.state as { exito?: string } | null)?.exito;
  const cerrar = () => navigate(`/mis-turnos/${turnoId}`, { replace: true });

  if (turno.isPending) return <Cargando />;
  if (turno.error || !turno.data) return <ErrorAlert error={turno.error} titulo="No encontramos este turno" reintentar={() => void turno.refetch()} />;
  const t = turno.data;

  // Desde el email "Cancelar Turno" de un turno que espera decisión tras una emergencia, la
  // cancelación reembolsa el 100 %: se muestra ese diálogo en lugar de la advertencia.
  const accionEfectiva = accion === 'cancelar' && t.esperandoDecisionCliente ? 'reembolso' : accion;

  return (
    <div className="mx-auto max-w-3xl space-y-5">
      <PageHeader
        antes={
          <Link to="/mis-turnos" className="inline-flex min-h-11 items-center gap-2 rounded-control text-md font-semibold text-secondary-strong hover:underline">
            <ArrowLeft className="size-5" aria-hidden /> Mis turnos
          </Link>
        }
        titulo={`Turno ${t.codigoReserva}`}
        descripcion="Revisá los datos de tu turno. Desde acá podés reprogramarlo o cancelarlo."
      />
      {exito && <Alert tipo="exito">{exito}</Alert>}
      <ResumenTurno turno={t} />
      <Card>
        <h2 className="mb-3 text-xl font-bold">¿Qué querés hacer?</h2>
        <AccionesTurnoCliente turno={t} conDetalle={false} />
      </Card>
      <PoliticaCancelacion />
      {accionEfectiva === 'cancelar' && <DialogoCancelar turno={t} onCerrar={cerrar} />}
      {accionEfectiva === 'reembolso' && <DialogoReembolso turno={t} onCerrar={cerrar} />}
    </div>
  );
}

function DialogoCancelar({ turno, onCerrar }: { turno: Turno; onCerrar: () => void }) {
  const navigate = useNavigate();
  const cancelar = useCancelarTurno(turno.id);
  const [acepto, setAcepto] = useState(false);

  if (!turno.cancelable) {
    return (
      <Modal abierto titulo="No se puede cancelar" onCerrar={onCerrar} pie={<Button onClick={onCerrar}>Entendido</Button>}>
        <p className="text-md">Este turno ya no admite cancelación (estado actual: {turno.estado.toLowerCase().replace('_', ' ')}).</p>
      </Modal>
    );
  }

  const confirmar = () =>
    cancelar.mutate(true, {
      onSuccess: () => navigate(`/mis-turnos/${turno.id}`, { replace: true, state: { exito: 'Cancelaste el turno. El horario quedó libre.' } }),
    });

  return (
    <Modal
      abierto
      tono="peligro"
      titulo="Cancelar turno"
      onCerrar={onCerrar}
      pie={
        <>
          <Button variante="secundario" onClick={onCerrar}>
            Volver
          </Button>
          <Button variante="peligro" disabled={!acepto} cargando={cancelar.isPending} onClick={confirmar} icono={<XCircle className="size-4" aria-hidden />}>
            Cancelar definitivamente
          </Button>
        </>
      }
    >
      <div className="rounded-control border-2 border-danger bg-danger-suave p-4 text-md font-bold text-danger-strong" role="alert">
        {ADVERTENCIA_NO_REEMBOLSO}
      </div>
      <p className="text-md">
        El negocio retiene el 100 % de lo abonado (<strong>{formatARS(turno.montoArs)}</strong>) en concepto de reserva de agenda.
        {turno.reprogramable && ' Todavía podés reprogramarlo sin costo en lugar de cancelarlo.'}
      </p>
      {turno.reprogramable && (
        <Link to={`/mis-turnos/${turno.id}/reprogramar`} className={`${clasesBoton('secundario')} w-full`}>
          Prefiero reprogramar sin costo
        </Link>
      )}
      <Checkbox checked={acepto} onChange={(e) => setAcepto(e.target.checked)} etiqueta="Entiendo que, si cancelo sin reprogramar, no se me devolverá el dinero abonado." />
      <ErrorAlert error={cancelar.error} />
    </Modal>
  );
}

function DialogoReembolso({ turno, onCerrar }: { turno: Turno; onCerrar: () => void }) {
  const navigate = useNavigate();
  const reembolso = useCancelarConReembolso(turno.id);

  if (!turno.esperandoDecisionCliente) {
    return (
      <Modal abierto titulo="Reembolso no disponible" onCerrar={onCerrar} pie={<Button onClick={onCerrar}>Entendido</Button>}>
        <p className="text-md">El reembolso del 100 % solo aplica cuando el prestador cancela tu turno por un imprevisto y todavía no elegiste qué hacer.</p>
      </Modal>
    );
  }

  const confirmar = () =>
    reembolso.mutate(undefined, {
      onSuccess: () =>
        navigate(`/mis-turnos/${turno.id}`, { replace: true, state: { exito: `Cancelaste el turno. Te reembolsamos el 100 % (${formatARS(turno.montoArs)}).` } }),
    });

  return (
    <Modal
      abierto
      titulo="Cancelar y recibir reembolso del 100 %"
      onCerrar={onCerrar}
      pie={
        <>
          <Button variante="secundario" onClick={onCerrar}>
            Volver
          </Button>
          <Button variante="acento" cargando={reembolso.isPending} onClick={confirmar} icono={<RotateCcw className="size-4" aria-hidden />}>
            Confirmar reembolso
          </Button>
        </>
      }
    >
      <p className="text-md">
        El prestador canceló tu turno por un imprevisto{turno.motivoCancelacion ? ` (“${turno.motivoCancelacion}”)` : ''}. Si confirmás, se cancela definitivamente y se te
        reembolsa el <strong>100 %: {formatARS(turno.montoArs)}</strong>.
      </p>
      <p className="text-md">
        También podés{' '}
        <Link to={`/mis-turnos/${turno.id}/reprogramar`} className="font-semibold text-secondary-strong underline underline-offset-2">
          reprogramarlo sin cargo
        </Link>
        .
      </p>
      <ErrorAlert error={reembolso.error} />
    </Modal>
  );
}
