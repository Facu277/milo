import { ListChecks, Pencil, Power, PowerOff, UserPlus } from 'lucide-react';
import { useRef, useState, type FormEvent } from 'react';
import {
  useActualizarEmpleado,
  useAdminEmpleados,
  useAdminServicios,
  useCambiarActivoEmpleado,
  useCrearEmpleado,
  useHabilitacionServicio,
} from '../../api/admin';
import { aApiError } from '../../api/errors';
import type { Empleado } from '../../api/types';
import { useAuth } from '../../auth/useAuth';
import { Alert } from '../../components/ui/Alert';
import { Badge } from '../../components/ui/Badge';
import { Button } from '../../components/ui/Button';
import { Card, PageHeader } from '../../components/ui/Card';
import { Cargando, ErrorAlert, EstadoConsulta, Vacio } from '../../components/ui/Estados';
import { Checkbox, Input, Select } from '../../components/ui/Field';
import { Modal } from '../../components/ui/Modal';
import { ModalConfirmacion } from '../../components/ui/ModalConfirmacion';
import { useEnfocarPrimerError } from '../../lib/useEnfocarPrimerError';
import { hayErrores, validarEmpleado } from './validacion';

export function AdminEmpleadosPage() {
  const empleados = useAdminEmpleados();
  const cambiarActivo = useCambiarActivoEmpleado();
  const { usuario } = useAuth();
  const [editando, setEditando] = useState<Empleado | 'nuevo' | null>(null);
  const [habilitando, setHabilitando] = useState<string | null>(null);
  const [aDesactivar, setADesactivar] = useState<Empleado | null>(null);
  const cerrarDesactivar = () => {
    setADesactivar(null);
    cambiarActivo.reset();
  };
  const empleadoHabilitando = empleados.data?.find((e) => e.id === habilitando) ?? null;

  return (
    <div>
      <PageHeader
        titulo="Equipo"
        descripcion="Acá ves a las personas de tu negocio. Tocá “Servicios” para elegir qué atiende cada una, o “Sumar integrante” para agregar a alguien."
        acciones={
          <Button variante="acento" onClick={() => setEditando('nuevo')} icono={<UserPlus className="size-5" aria-hidden />}>
            Sumar integrante
          </Button>
        }
      />
      <ErrorAlert error={aDesactivar ? null : cambiarActivo.error} className="mb-4" />
      <EstadoConsulta consulta={empleados} vacio={<Vacio titulo="Todavía no hay integrantes.">Tocá “Sumar integrante” para invitar a la primera persona de tu equipo.</Vacio>}>
        {(lista) => (
          <ul className="grid gap-5 md:grid-cols-2 [&>li]:min-w-0">
            {lista.map((e) => (
              <li key={e.id}>
                <Card className="flex h-full flex-col gap-4">
                  <div className="flex flex-wrap items-start justify-between gap-2">
                    <div className="min-w-0">
                      <p className="text-lg font-bold">{e.nombreCompleto}</p>
                      <p className="truncate text-sm text-primary/75">
                        {e.email}
                        {e.telefono ? ` · ${e.telefono}` : ''}
                      </p>
                      <p className="text-sm text-primary/75">{e.especializacion ?? 'Sin especialización'}</p>
                    </div>
                    <div className="flex shrink-0 gap-1">
                      <Badge tono={e.rol === 'ADMIN' ? 'primario' : 'neutro'}>{e.rol === 'ADMIN' ? 'Admin' : 'Empleado'}</Badge>
                      {!e.activo && <Badge tono="peligro">Inactivo</Badge>}
                    </div>
                  </div>
                  <div>
                    <p className="text-sm font-semibold text-primary/75">Servicios habilitados</p>
                    {e.servicios.length === 0 ? (
                      <p className="mt-1 text-sm font-semibold text-warning-strong">Ninguno: no puede recibir reservas.</p>
                    ) : (
                      <div className="mt-2 flex flex-wrap gap-1.5">
                        {e.servicios.map((s) => (
                          <Badge key={s.servicioId} tono={s.activo ? 'secundario' : 'neutro'}>
                            {s.nombre}
                          </Badge>
                        ))}
                      </div>
                    )}
                  </div>
                  <div className="mt-auto flex flex-wrap gap-2">
                    <Button variante="secundario" tamanio="sm" onClick={() => setHabilitando(e.id)} icono={<ListChecks className="size-4" aria-hidden />}>
                      Servicios
                    </Button>
                    <Button variante="secundario" tamanio="sm" onClick={() => setEditando(e)} icono={<Pencil className="size-4" aria-hidden />}>
                      Editar
                    </Button>
                    {e.id !== usuario?.id && (
                      <Button
                        variante={e.activo ? 'peligro-borde' : 'secundario'}
                        tamanio="sm"
                        disabled={cambiarActivo.isPending}
                        // Desactivar quita el acceso y lo saca del portal: se confirma (activar no).
                        onClick={() => (e.activo ? setADesactivar(e) : cambiarActivo.mutate({ id: e.id, activo: true }))}
                        icono={e.activo ? <PowerOff className="size-4" aria-hidden /> : <Power className="size-4" aria-hidden />}
                      >
                        {e.activo ? 'Desactivar' : 'Activar'}
                      </Button>
                    )}
                  </div>
                </Card>
              </li>
            ))}
          </ul>
        )}
      </EstadoConsulta>
      <ModalConfirmacion
        abierto={aDesactivar !== null}
        titulo="Desactivar integrante"
        textoConfirmar="Desactivar"
        cargando={cambiarActivo.isPending}
        error={cambiarActivo.error}
        onCerrar={cerrarDesactivar}
        onConfirmar={() => aDesactivar && cambiarActivo.mutate({ id: aDesactivar.id, activo: false }, { onSuccess: cerrarDesactivar })}
      >
        <p>
          {aDesactivar?.nombreCompleto} no va a poder ingresar a Milo y deja de aparecer como prestador en el portal de reservas hasta que lo
          vuelvas a activar. Sus turnos ya reservados no se cancelan.
        </p>
      </ModalConfirmacion>
      {editando && <EmpleadoModal empleado={editando === 'nuevo' ? null : editando} onCerrar={() => setEditando(null)} />}
      {empleadoHabilitando && <HabilitacionModal empleado={empleadoHabilitando} onCerrar={() => setHabilitando(null)} />}
    </div>
  );
}

function EmpleadoModal({ empleado, onCerrar }: { empleado: Empleado | null; onCerrar: () => void }) {
  const crear = useCrearEmpleado();
  const actualizar = useActualizarEmpleado();
  const mut = empleado ? actualizar : crear;
  const [form, setForm] = useState({
    nombreCompleto: empleado?.nombreCompleto ?? '',
    email: empleado?.email ?? '',
    telefono: empleado?.telefono ?? '',
    password: '',
    rol: (empleado?.rol === 'ADMIN' ? 'ADMIN' : 'EMPLEADO') as 'ADMIN' | 'EMPLEADO',
    especializacion: empleado?.especializacion ?? '',
  });
  const [errores, setErrores] = useState<ReturnType<typeof validarEmpleado>>({});
  const [intentoFallido, setIntentoFallido] = useState(0);
  const contenedor = useRef<HTMLFormElement>(null);
  useEnfocarPrimerError(contenedor, intentoFallido);
  const e = mut.error ? aApiError(mut.error) : null;
  const set = (c: keyof typeof form) => (ev: React.ChangeEvent<HTMLInputElement | HTMLSelectElement>) => setForm((f) => ({ ...f, [c]: ev.target.value }));

  const guardar = (ev?: FormEvent) => {
    ev?.preventDefault();
    const validacion = validarEmpleado(form, !empleado);
    setErrores(validacion);
    if (hayErrores(validacion)) {
      setIntentoFallido((n) => n + 1);
      return;
    }
    const comunes = {
      nombreCompleto: form.nombreCompleto.trim(),
      telefono: form.telefono.trim() || null,
      rol: form.rol,
      especializacion: form.especializacion.trim() || null,
    };
    if (empleado) {
      actualizar.mutate({ id: empleado.id, req: comunes }, { onSuccess: onCerrar });
    } else {
      crear.mutate({ ...comunes, email: form.email.trim(), password: form.password }, { onSuccess: onCerrar });
    }
  };

  return (
    <Modal
      abierto
      titulo={empleado ? 'Editar integrante' : 'Sumar integrante'}
      onCerrar={onCerrar}
      pie={
        <>
          <Button variante="secundario" onClick={onCerrar}>
            Cancelar
          </Button>
          <Button variante="acento" cargando={mut.isPending} onClick={() => guardar()}>
            Guardar
          </Button>
        </>
      }
    >
      <form ref={contenedor} onSubmit={guardar} className="space-y-4" noValidate>
        <Input etiqueta="Nombre completo" required value={form.nombreCompleto} onChange={set('nombreCompleto')} error={errores.nombreCompleto ?? e?.errorDe('nombreCompleto')} maxLength={150} />
        {!empleado && (
          <>
            <Input etiqueta="Email de acceso" type="email" required value={form.email} onChange={set('email')} error={errores.email ?? e?.errorDe('email')} />
            <Input etiqueta="Contraseña inicial" type="password" autoComplete="new-password" required value={form.password} onChange={set('password')} error={errores.password ?? e?.errorDe('password')} ayuda="Entre 8 y 72 caracteres. Compartila por un canal seguro." />
          </>
        )}
        <Input etiqueta="Teléfono" type="tel" value={form.telefono} onChange={set('telefono')} error={errores.telefono ?? e?.errorDe('telefono')} />
        <Select etiqueta="Rol" value={form.rol} onChange={set('rol')} error={e?.errorDe('rol')}>
          <option value="EMPLEADO">Empleado (prestador)</option>
          <option value="ADMIN">Admin</option>
        </Select>
        <Input etiqueta="Especialización" value={form.especializacion} onChange={set('especializacion')} error={e?.errorDe('especializacion')} maxLength={150} />
        {e && !e.errores.length && <Alert tipo="peligro">{e.message}</Alert>}
        <button type="submit" className="hidden" aria-hidden tabIndex={-1} />
      </form>
    </Modal>
  );
}

function HabilitacionModal({ empleado, onCerrar }: { empleado: Empleado; onCerrar: () => void }) {
  const servicios = useAdminServicios();
  const habilitacion = useHabilitacionServicio();
  const habilitados = new Set(empleado.servicios.map((s) => s.servicioId));

  return (
    <Modal abierto titulo={`Servicios de ${empleado.nombreCompleto}`} onCerrar={onCerrar} pie={<Button variante="acento" onClick={onCerrar}>Listo</Button>}>
      <p className="text-md text-primary/75">Solo se pueden reservar turnos con un par empleado/servicio habilitado. Quitar un servicio borra también sus franjas de agenda.</p>
      {servicios.isPending ? (
        <Cargando />
      ) : servicios.error ? (
        <ErrorAlert error={servicios.error} />
      ) : (
        <ul className="space-y-3">
          {servicios.data.map((s) => (
            <li key={s.id}>
              <Checkbox
                checked={habilitados.has(s.id)}
                disabled={habilitacion.isPending}
                onChange={(ev) => habilitacion.mutate({ empleadoId: empleado.id, servicioId: s.id, habilitar: ev.target.checked })}
                etiqueta={
                  <span>
                    {s.nombre} {!s.activo && <Badge tono="peligro">Inactivo</Badge>}
                  </span>
                }
              />
            </li>
          ))}
        </ul>
      )}
      <ErrorAlert error={habilitacion.error} />
    </Modal>
  );
}
