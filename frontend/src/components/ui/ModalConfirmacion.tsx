import type { ReactNode } from 'react';
import { Button } from './Button';
import { ErrorAlert } from './Estados';
import { Modal } from './Modal';

/**
 * Confirmación antes de una acción destructiva o que saca algo del portal (eliminar franja,
 * desactivar servicio o integrante). Mismo patrón que la "Baja" de un servicio: diálogo con
 * "Cancelar" (foco inicial, la opción segura) y el botón de la acción. Si el backend rechaza la
 * acción, el error se muestra dentro del diálogo y este queda abierto.
 */
export function ModalConfirmacion({
  abierto,
  titulo,
  children,
  textoConfirmar,
  onConfirmar,
  onCerrar,
  cargando = false,
  error,
  tono = 'peligro',
  textoCerrar = 'Cancelar',
}: {
  abierto: boolean;
  titulo: string;
  children: ReactNode;
  textoConfirmar: string;
  onConfirmar: () => void;
  onCerrar: () => void;
  cargando?: boolean;
  error?: unknown;
  tono?: 'normal' | 'peligro';
  /** Texto del botón seguro; conviene cambiarlo cuando la acción misma es "cancelar algo". */
  textoCerrar?: string;
}) {
  return (
    <Modal
      abierto={abierto}
      tono={tono}
      titulo={titulo}
      onCerrar={onCerrar}
      pie={
        <>
          <Button variante="secundario" onClick={onCerrar}>
            {textoCerrar}
          </Button>
          <Button variante={tono === 'peligro' ? 'peligro' : 'primario'} cargando={cargando} onClick={onConfirmar}>
            {textoConfirmar}
          </Button>
        </>
      }
    >
      <div className="space-y-3 text-md">{children}</div>
      <ErrorAlert error={error} />
    </Modal>
  );
}
