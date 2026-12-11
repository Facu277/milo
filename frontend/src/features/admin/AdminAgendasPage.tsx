import { CalendarRange, Plus } from 'lucide-react';
import { useState } from 'react';
import { useAdminAgendas, useAdminEmpleados, useEliminarFranjaAdmin, useGuardarFranjaAdmin, useNegocioConfig } from '../../api/admin';
import type { AgendaFranja } from '../../api/types';
import { Button } from '../../components/ui/Button';
import { PageHeader } from '../../components/ui/Card';
import { EstadoConsulta, Vacio } from '../../components/ui/Estados';
import { Select } from '../../components/ui/Field';
import { Modal } from '../../components/ui/Modal';
import { AgendaFranjasLista } from './AgendaFranjasLista';
import { ConfirmarEliminarFranja } from './ConfirmarEliminarFranja';
import { FranjaForm } from './FranjaForm';

export function AdminAgendasPage() {
  const [empleadoId, setEmpleadoId] = useState('');
  const empleados = useAdminEmpleados();
  const config = useNegocioConfig();
  const agendas = useAdminAgendas(empleadoId || null);
  const guardar = useGuardarFranjaAdmin();
  const eliminar = useEliminarFranjaAdmin();
  const [editando, setEditando] = useState<{ franja: AgendaFranja | null; empleadoId: string } | null>(null);
  const [aEliminar, setAEliminar] = useState<AgendaFranja | null>(null);
  const flexible = config.data ? !config.data.duracionDefinidaPorAdmin : false;
  const empleadoForm = empleados.data?.find((e) => e.id === editando?.empleadoId);

  const cerrar = () => {
    setEditando(null);
    guardar.reset();
  };
  const cerrarEliminar = () => {
    setAEliminar(null);
    eliminar.reset();
  };

  return (
    <div>
      <PageHeader
        titulo="Agendas del equipo"
        descripcion="Acá definís cuándo atiende cada prestador. Elegí un prestador y tocá “Nueva franja”: con estas franjas se calculan los horarios libres del portal."
        acciones={
          <div className="flex w-full flex-wrap items-end gap-3 sm:w-auto">
            <Select etiqueta="Prestador" value={empleadoId} onChange={(e) => setEmpleadoId(e.target.value)}>
              <option value="">Todos</option>
              {empleados.data?.map((e) => (
                <option key={e.id} value={e.id}>
                  {e.nombreCompleto}
                </option>
              ))}
            </Select>
            <Button
              variante="acento"
              disabled={!empleadoId}
              title={empleadoId ? undefined : 'Elegí un prestador para agregarle una franja'}
              onClick={() => setEditando({ franja: null, empleadoId })}
              icono={<Plus className="size-5" aria-hidden />}
            >
              Nueva franja
            </Button>
          </div>
        }
      />
      <EstadoConsulta consulta={agendas} vacio={<Vacio titulo="No hay franjas cargadas." icono={CalendarRange}>{empleadoId ? 'Agregá la primera con “Nueva franja”.' : 'Elegí un prestador para agregarle franjas.'}</Vacio>}>
        {(franjas) => (
          <AgendaFranjasLista
            franjas={franjas}
            mostrarEmpleado={!empleadoId}
            onEditar={(f) => setEditando({ franja: f, empleadoId: f.empleadoId })}
            onEliminar={setAEliminar}
            eliminando={eliminar.isPending}
          />
        )}
      </EstadoConsulta>
      <ConfirmarEliminarFranja
        franja={aEliminar}
        mostrarEmpleado
        eliminando={eliminar.isPending}
        error={eliminar.error}
        onCerrar={cerrarEliminar}
        onConfirmar={(f) => eliminar.mutate(f.id, { onSuccess: cerrarEliminar })}
      />
      {editando && (
        <Modal abierto titulo={`${editando.franja ? 'Editar' : 'Nueva'} franja · ${empleadoForm?.nombreCompleto ?? ''}`} onCerrar={cerrar}>
          <FranjaForm
            servicios={empleadoForm?.servicios ?? []}
            inicial={editando.franja}
            flexible={flexible}
            guardando={guardar.isPending}
            error={guardar.error}
            onCancelar={cerrar}
            onGuardar={(req) => guardar.mutate({ ...(editando.franja ? { id: editando.franja.id } : {}), empleadoId: editando.empleadoId, req }, { onSuccess: cerrar })}
          />
        </Modal>
      )}
    </div>
  );
}
