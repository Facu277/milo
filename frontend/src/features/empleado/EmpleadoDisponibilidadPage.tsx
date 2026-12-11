import { Clock, Plus } from 'lucide-react';
import { useState } from 'react';
import { useEliminarMiFranja, useGuardarMiFranja, useMiAgenda, useMisServiciosPrestador } from '../../api/empleado';
import type { AgendaFranja } from '../../api/types';
import { Badge } from '../../components/ui/Badge';
import { Button } from '../../components/ui/Button';
import { Card, PageHeader } from '../../components/ui/Card';
import { EstadoConsulta, Vacio } from '../../components/ui/Estados';
import { Modal } from '../../components/ui/Modal';
import { AgendaFranjasLista } from '../admin/AgendaFranjasLista';
import { ConfirmarEliminarFranja } from '../admin/ConfirmarEliminarFranja';
import { FranjaForm } from '../admin/FranjaForm';

/** Disponibilidad propia: días, franjas, intervalo (buffer) y duración en modo flexible. */
export function EmpleadoDisponibilidadPage() {
  const servicios = useMisServiciosPrestador();
  const agenda = useMiAgenda();
  const guardar = useGuardarMiFranja();
  const eliminar = useEliminarMiFranja();
  const [editando, setEditando] = useState<AgendaFranja | 'nueva' | null>(null);
  const [aEliminar, setAEliminar] = useState<AgendaFranja | null>(null);
  // Un servicio sin duración fija indica que el negocio delega la duración en el prestador.
  const flexible = (servicios.data ?? []).some((s) => s.duracionMinutos === null);

  const cerrar = () => {
    setEditando(null);
    guardar.reset();
  };
  const cerrarEliminar = () => {
    setAEliminar(null);
    eliminar.reset();
  };

  return (
    <div className="space-y-6">
      <PageHeader
        titulo="Mi disponibilidad"
        descripcion="Acá definís qué días y en qué horarios atendés. Tocá “Nueva franja” para sumar un horario; los clientes solo ven turnos dentro de tus franjas."
        acciones={
          <Button variante="acento" onClick={() => setEditando('nueva')} disabled={!servicios.data?.length} icono={<Plus className="size-5" aria-hidden />}>
            Nueva franja
          </Button>
        }
      />
      <Card>
        <h2 className="mb-3 text-xl font-bold">Servicios que tengo habilitados</h2>
        <EstadoConsulta consulta={servicios} vacio={<p className="text-md text-primary/75">Todavía no tenés servicios habilitados: pedíselo al admin del negocio.</p>}>
          {(lista) => (
            <div className="flex flex-wrap gap-2">
              {lista.map((s) => (
                <Badge key={s.servicioId} tono={s.activo ? 'secundario' : 'neutro'}>
                  {s.nombre} · {s.duracionMinutos ? `${s.duracionMinutos} min` : 'duración a definir por vos'}
                </Badge>
              ))}
            </div>
          )}
        </EstadoConsulta>
      </Card>
      <EstadoConsulta consulta={agenda} vacio={<Vacio titulo="No cargaste franjas todavía." icono={Clock}>Sin franjas no aparecés en el portal de reservas.</Vacio>}>
        {(franjas) => <AgendaFranjasLista franjas={franjas} mostrarEmpleado={false} onEditar={setEditando} onEliminar={setAEliminar} eliminando={eliminar.isPending} />}
      </EstadoConsulta>
      <ConfirmarEliminarFranja
        franja={aEliminar}
        mostrarEmpleado={false}
        eliminando={eliminar.isPending}
        error={eliminar.error}
        onCerrar={cerrarEliminar}
        onConfirmar={(f) => eliminar.mutate(f.id, { onSuccess: cerrarEliminar })}
      />
      {editando && (
        <Modal abierto titulo={editando === 'nueva' ? 'Nueva franja' : 'Editar franja'} onCerrar={cerrar}>
          <FranjaForm
            servicios={servicios.data ?? []}
            inicial={editando === 'nueva' ? null : editando}
            flexible={flexible}
            guardando={guardar.isPending}
            error={guardar.error}
            onCancelar={cerrar}
            onGuardar={(req) => guardar.mutate({ ...(editando !== 'nueva' ? { id: editando.id } : {}), req }, { onSuccess: cerrar })}
          />
        </Modal>
      )}
    </div>
  );
}
