import { Pencil, Plus, Power, PowerOff, Trash2 } from 'lucide-react';
import { useRef, useState, type FormEvent } from 'react';
import { useAdminServicios, useBajaServicio, useCambiarActivoServicio, useGuardarServicio, useNegocioConfig } from '../../api/admin';
import { aApiError } from '../../api/errors';
import type { Servicio } from '../../api/types';
import { Alert } from '../../components/ui/Alert';
import { Badge } from '../../components/ui/Badge';
import { Button } from '../../components/ui/Button';
import { PageHeader } from '../../components/ui/Card';
import { ErrorAlert, EstadoConsulta, Vacio } from '../../components/ui/Estados';
import { Input, Textarea } from '../../components/ui/Field';
import { Modal } from '../../components/ui/Modal';
import { ModalConfirmacion } from '../../components/ui/ModalConfirmacion';
import { formatARS, montoParaTransferir, parsearMontoArs } from '../../lib/format';
import { useEnfocarPrimerError } from '../../lib/useEnfocarPrimerError';
import { hayErrores, validarServicio } from './validacion';

export function AdminServiciosPage() {
  const servicios = useAdminServicios();
  const config = useNegocioConfig();
  const cambiarActivo = useCambiarActivoServicio();
  const baja = useBajaServicio();
  const [editando, setEditando] = useState<Servicio | 'nuevo' | null>(null);
  const [aDarDeBaja, setADarDeBaja] = useState<Servicio | null>(null);
  const [aDesactivar, setADesactivar] = useState<Servicio | null>(null);
  const cerrarDesactivar = () => {
    setADesactivar(null);
    cambiarActivo.reset();
  };
  const duracionFija = config.data?.duracionDefinidaPorAdmin ?? true;

  return (
    <div>
      <PageHeader
        titulo="Servicios"
        descripcion={
          duracionFija
            ? 'Acá cargás lo que ofrece tu negocio. La duración de cada servicio la definís vos. Tocá “Nuevo servicio” para sumar uno.'
            : 'Acá cargás lo que ofrece tu negocio. Duración flexible: la define cada empleado en su agenda. Tocá “Nuevo servicio” para sumar uno.'
        }
        acciones={
          <Button variante="acento" onClick={() => setEditando('nuevo')} icono={<Plus className="size-5" aria-hidden />}>
            Nuevo servicio
          </Button>
        }
      />
      <ErrorAlert error={(aDesactivar ? null : cambiarActivo.error) ?? baja.error} className="mb-4" />
      <EstadoConsulta consulta={servicios} vacio={<Vacio titulo="Todavía no cargaste servicios.">Tocá “Nuevo servicio” para publicar el primero en el portal.</Vacio>}>
        {(lista) => (
          <div className="md:overflow-x-auto md:rounded-card md:border md:border-borde md:bg-white md:shadow-card">
            <table role="table" className="tabla-apilada w-full text-md md:min-w-[44rem]">
              <thead role="rowgroup" className="bg-base text-left text-sm font-semibold text-primary/75">
                <tr role="row">
                  <th role="columnheader" scope="col" className="px-5 py-3">Servicio</th>
                  <th role="columnheader" scope="col" className="px-3 py-3 text-right">Monto</th>
                  <th role="columnheader" scope="col" className="px-3 py-3 text-right">Duración</th>
                  <th role="columnheader" scope="col" className="px-3 py-3">Estado</th>
                  <th role="columnheader" scope="col" className="px-5 py-3 text-right">Acciones</th>
                </tr>
              </thead>
              <tbody role="rowgroup" className="divide-y divide-primary/10">
                {lista.map((s) => (
                  <tr role="row" key={s.id}>
                    <td role="cell" className="px-5 py-4">
                      <p className="text-lg font-bold md:text-md">{s.nombre}</p>
                      <p className="text-sm text-primary/75">{s.especializacion ?? '—'}</p>
                    </td>
                    <td role="cell" data-etiqueta="Monto" className="px-3 py-4 text-right font-semibold tabular-nums">{formatARS(s.montoArs)}</td>
                    <td role="cell" data-etiqueta="Duración" className="px-3 py-4 text-right">{s.duracionMinutos ? `${s.duracionMinutos} min` : 'Flexible'}</td>
                    <td role="cell" data-etiqueta="Estado" className="px-3 py-4">{s.activo ? <Badge tono="acento">Activo</Badge> : <Badge tono="peligro">Inactivo</Badge>}</td>
                    <td role="cell" className="px-5 py-4">
                      <div className="flex flex-wrap justify-end gap-2">
                        <Button variante="secundario" tamanio="sm" onClick={() => setEditando(s)} icono={<Pencil className="size-4" aria-hidden />}>
                          Editar
                        </Button>
                        <Button
                          variante="secundario"
                          tamanio="sm"
                          // Desactivar saca el servicio del portal: se confirma (activar no).
                          onClick={() => (s.activo ? setADesactivar(s) : cambiarActivo.mutate({ id: s.id, activo: true }))}
                          disabled={cambiarActivo.isPending}
                          icono={s.activo ? <PowerOff className="size-4" aria-hidden /> : <Power className="size-4" aria-hidden />}
                        >
                          {s.activo ? 'Desactivar' : 'Activar'}
                        </Button>
                        {s.activo && (
                          <Button variante="peligro-borde" tamanio="sm" onClick={() => setADarDeBaja(s)} icono={<Trash2 className="size-4" aria-hidden />}>
                            Baja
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
      <ModalConfirmacion
        abierto={aDesactivar !== null}
        titulo="Desactivar el servicio"
        textoConfirmar="Desactivar"
        cargando={cambiarActivo.isPending}
        error={cambiarActivo.error}
        onCerrar={cerrarDesactivar}
        onConfirmar={() => aDesactivar && cambiarActivo.mutate({ id: aDesactivar.id, activo: false }, { onSuccess: cerrarDesactivar })}
      >
        <p>
          “{aDesactivar?.nombre}” deja de aparecer en el portal de reservas hasta que lo vuelvas a activar. Los turnos ya reservados se mantienen.
        </p>
      </ModalConfirmacion>
      {editando && <ServicioModal servicio={editando === 'nuevo' ? null : editando} duracionFija={duracionFija} onCerrar={() => setEditando(null)} />}
      <Modal
        abierto={aDarDeBaja !== null}
        tono="peligro"
        titulo="Dar de baja el servicio"
        onCerrar={() => setADarDeBaja(null)}
        pie={
          <>
            <Button variante="secundario" onClick={() => setADarDeBaja(null)}>
              Cancelar
            </Button>
            <Button variante="peligro" cargando={baja.isPending} onClick={() => aDarDeBaja && baja.mutate(aDarDeBaja.id, { onSuccess: () => setADarDeBaja(null) })}>
              Dar de baja
            </Button>
          </>
        }
      >
        <p className="text-md">
          “{aDarDeBaja?.nombre}” deja de ofrecerse en el portal. Es una baja lógica: el historial de turnos se conserva y podés reactivarlo más adelante.
        </p>
      </Modal>
    </div>
  );
}

function ServicioModal({ servicio, duracionFija, onCerrar }: { servicio: Servicio | null; duracionFija: boolean; onCerrar: () => void }) {
  const guardar = useGuardarServicio();
  const [form, setForm] = useState({
    nombre: servicio?.nombre ?? '',
    descripcion: servicio?.descripcion ?? '',
    especializacion: servicio?.especializacion ?? '',
    // El backend manda "16500.00": se muestra en formato argentino ("16500,00").
    montoArs: servicio ? montoParaTransferir(servicio.montoArs) : '',
    duracionMinutos: servicio?.duracionMinutos ? String(servicio.duracionMinutos) : '',
  });
  const [errores, setErrores] = useState<ReturnType<typeof validarServicio>>({});
  const [intentoFallido, setIntentoFallido] = useState(0);
  const contenedor = useRef<HTMLFormElement>(null);
  useEnfocarPrimerError(contenedor, intentoFallido);
  const e = guardar.error ? aApiError(guardar.error) : null;
  const set = (c: keyof typeof form) => (ev: React.ChangeEvent<HTMLInputElement | HTMLTextAreaElement>) => setForm((f) => ({ ...f, [c]: ev.target.value }));
  const monto = parsearMontoArs(form.montoArs);

  const submit = (ev?: FormEvent) => {
    ev?.preventDefault();
    const validacion = validarServicio(form, duracionFija);
    setErrores(validacion);
    if (hayErrores(validacion) || monto === null) {
      setIntentoFallido((n) => n + 1);
      return;
    }
    guardar.mutate(
      {
        ...(servicio ? { id: servicio.id } : {}),
        req: {
          nombre: form.nombre.trim(),
          descripcion: form.descripcion.trim() || null,
          especializacion: form.especializacion.trim() || null,
          montoArs: monto,
          duracionMinutos: form.duracionMinutos.trim() ? Number(form.duracionMinutos) : null,
        },
      },
      { onSuccess: onCerrar },
    );
  };

  return (
    <Modal
      abierto
      titulo={servicio ? 'Editar servicio' : 'Nuevo servicio'}
      onCerrar={onCerrar}
      pie={
        <>
          <Button variante="secundario" onClick={onCerrar}>
            Cancelar
          </Button>
          <Button variante="acento" cargando={guardar.isPending} onClick={() => submit()}>
            Guardar
          </Button>
        </>
      }
    >
      <form ref={contenedor} onSubmit={submit} className="space-y-4" noValidate>
        <Input etiqueta="Nombre" required value={form.nombre} onChange={set('nombre')} error={errores.nombre ?? e?.errorDe('nombre')} maxLength={150} />
        <Input etiqueta="Especialización" value={form.especializacion} onChange={set('especializacion')} error={e?.errorDe('especializacion')} maxLength={150} />
        <Textarea etiqueta="Descripción" value={form.descripcion} onChange={set('descripcion')} error={e?.errorDe('descripcion')} maxLength={2000} />
        <Input
          etiqueta="Monto (ARS)"
          required
          inputMode="decimal"
          value={form.montoArs}
          onChange={set('montoArs')}
          error={errores.montoArs ?? e?.errorDe('montoArs')}
          ayuda={monto !== null ? `Se muestra como ${formatARS(monto)}` : 'Ej.: 15.000 o 15.000,50'}
        />
        <Input
          etiqueta="Duración (minutos)"
          type="number"
          min={1}
          max={720}
          step={1}
          required={duracionFija}
          value={form.duracionMinutos}
          onChange={set('duracionMinutos')}
          error={errores.duracionMinutos ?? e?.errorDe('duracionMinutos')}
          ayuda={duracionFija ? 'Obligatoria: tu negocio usa duración fija por servicio.' : 'Opcional: la duración la define cada empleado.'}
        />
        {e && !e.errores.length && <Alert tipo="peligro">{e.message}</Alert>}
        <button type="submit" className="hidden" aria-hidden tabIndex={-1} />
      </form>
    </Modal>
  );
}
