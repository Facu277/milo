import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { useState } from 'react';
import { describe, expect, it, vi } from 'vitest';
import { expectSinViolaciones } from '../../test/axe';
import { Modal } from './Modal';

/** El padre re-renderiza en cada tecla y le pasa un onCerrar inline (caso real de la app). */
function Formulario({ onCerrar }: { onCerrar: () => void }) {
  const [abierto, setAbierto] = useState(false);
  const [nombre, setNombre] = useState('');
  const [clave, setClave] = useState('');
  return (
    <main>
      <h1>Página</h1>
      <button type="button" onClick={() => setAbierto(true)}>
        Abrir
      </button>
      <Modal
        abierto={abierto}
        titulo="Diálogo de prueba"
        onCerrar={() => {
          onCerrar();
          setAbierto(false);
        }}
        pie={<button type="button">Aceptar</button>}
      >
        <label htmlFor="nombre">Nombre</label>
        <input id="nombre" value={nombre} onChange={(e) => setNombre(e.target.value)} />
        <label htmlFor="clave">Clave</label>
        <input id="clave" type="password" value={clave} onChange={(e) => setClave(e.target.value)} />
      </Modal>
    </main>
  );
}

describe('<Modal />', () => {
  it('enfoca el primer campo, no lo mueve al re-renderizar el padre y devuelve el foco al cerrar', async () => {
    const onCerrar = vi.fn();
    render(<Formulario onCerrar={onCerrar} />);
    const abrir = screen.getByRole('button', { name: 'Abrir' });
    await userEvent.click(abrir);
    expect(screen.getByLabelText('Nombre')).toHaveFocus();

    await userEvent.click(screen.getByLabelText('Clave'));
    await userEvent.keyboard('secreta');
    expect(screen.getByLabelText('Clave')).toHaveValue('secreta');
    expect(screen.getByLabelText('Clave')).toHaveFocus();

    await userEvent.keyboard('{Escape}');
    expect(onCerrar).toHaveBeenCalledTimes(1);
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(abrir).toHaveFocus();
  });

  it('Tab y Shift+Tab quedan atrapados dentro del diálogo', async () => {
    render(<Formulario onCerrar={vi.fn()} />);
    await userEvent.click(screen.getByRole('button', { name: 'Abrir' }));
    const cerrar = screen.getByRole('button', { name: 'Cerrar' });
    const aceptar = screen.getByRole('button', { name: 'Aceptar' });

    aceptar.focus();
    await userEvent.tab();
    expect(cerrar).toHaveFocus();
    await userEvent.tab({ shift: true });
    expect(aceptar).toHaveFocus();
    await userEvent.tab({ shift: true });
    expect(screen.getByLabelText('Clave')).toHaveFocus();
  });

  it('expone role="dialog", aria-modal y nombre accesible, sin violaciones de axe', async () => {
    render(<Formulario onCerrar={vi.fn()} />);
    await userEvent.click(screen.getByRole('button', { name: 'Abrir' }));
    const dialogo = screen.getByRole('dialog', { name: 'Diálogo de prueba' });
    expect(dialogo).toHaveAttribute('aria-modal', 'true');
    await expectSinViolaciones();
  });
});
