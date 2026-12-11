import { Power, PowerOff } from 'lucide-react';
import { useState } from 'react';
import { useCambiarEstadoNegocio } from '../../api/owner';
import type { EstadoNegocio } from '../../api/types';
import { Button } from '../../components/ui/Button';
import { ErrorAlert } from '../../components/ui/Estados';
import { Textarea } from '../../components/ui/Field';
import { Modal } from '../../components/ui/Modal';

/** Habilitar / deshabilitar un negocio (motivo obligatorio al deshabilitar). */
export function CambioEstadoNegocio({ negocioId, nombre, estado }: { negocioId: string; nombre: string; estado: EstadoNegocio }) {
  const [abierto, setAbierto] = useState(false);
  const [motivo, setMotivo] = useState('');
  const [errorMotivo, setErrorMotivo] = useState<string>();
  const cambiar = useCambiarEstadoNegocio();
  const deshabilitar = estado === 'HABILITADO';

  const cerrar = () => {
    setAbierto(false);
    setMotivo('');
    setErrorMotivo(undefined);
    cambiar.reset();
  };

  const confirmar = () => {
    if (deshabilitar && !motivo.trim()) {
      setErrorMotivo('Indicá el motivo de la suspensión.');
      return;
    }
    cambiar.mutate(
      { negocioId, req: { estado: deshabilitar ? 'DESHABILITADO' : 'HABILITADO', ...(motivo.trim() ? { motivo: motivo.trim() } : {}) } },
      { onSuccess: cerrar },
    );
  };

  return (
    <>
      <Button
        variante={deshabilitar ? 'peligro-borde' : 'acento'}
        tamanio="sm"
        onClick={() => setAbierto(true)}
        icono={deshabilitar ? <PowerOff className="size-4" aria-hidden /> : <Power className="size-4" aria-hidden />}
      >
        {deshabilitar ? 'Deshabilitar' : 'Habilitar'}
      </Button>
      <Modal
        abierto={abierto}
        tono={deshabilitar ? 'peligro' : 'normal'}
        titulo={`${deshabilitar ? 'Deshabilitar' : 'Habilitar'} ${nombre}`}
        onCerrar={cerrar}
        pie={
          <>
            <Button variante="secundario" onClick={cerrar}>
              Cancelar
            </Button>
            <Button variante={deshabilitar ? 'peligro' : 'acento'} cargando={cambiar.isPending} onClick={confirmar}>
              Confirmar
            </Button>
          </>
        }
      >
        <p className="text-sm">
          {deshabilitar
            ? 'El negocio dejará de aparecer en el portal público, no podrá recibir nuevas reservas y su equipo perderá el acceso operativo hasta que lo reactives.'
            : 'El negocio volverá a estar visible en el portal y operativo.'}
        </p>
        <Textarea etiqueta={deshabilitar ? 'Motivo de la suspensión' : 'Motivo (opcional)'} required={deshabilitar} value={motivo} onChange={(e) => setMotivo(e.target.value)} error={errorMotivo} maxLength={1000} />
        <ErrorAlert error={cambiar.error} />
      </Modal>
    </>
  );
}
