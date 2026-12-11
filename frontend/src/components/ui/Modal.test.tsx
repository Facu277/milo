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

  it('vuelve inerte el resto de la app mientras está abierto y lo restaura al cerrar', async () => {
    const { container } = render(<Formulario onCerrar={vi.fn()} />);
    const ajeno = document.createElement('div');
    ajeno.setAttribute('inert', '');
    document.body.appendChild(ajeno);
    try {
      await userEvent.click(screen.getByRole('button', { name: 'Abrir' }));
      const dialogo = screen.getByRole('dialog');
      // El diálogo vive en un portal hijo de <body>, fuera de la raíz de la app.
      expect(container.contains(dialogo)).toBe(false);
      expect(container).toHaveAttribute('inert');
      expect(dialogo.closest('[inert]')).toBeNull();

      await userEvent.keyboard('{Escape}');
      expect(container).not.toHaveAttribute('inert');
      // Lo que ya era inerte antes de abrir el diálogo no se toca.
      expect(ajeno).toHaveAttribute('inert');
    } finally {
      ajeno.remove();
    }
  });

  it('diálogos apilados: solo el de arriba atiende Escape, el de abajo queda inerte y el foco vuelve en orden', async () => {
    function Apilados() {
      const [primero, setPrimero] = useState(false);
      const [segundo, setSegundo] = useState(false);
      return (
        <main>
          <button type="button" onClick={() => setPrimero(true)}>
            Abrir primero
          </button>
          <Modal abierto={primero} titulo="Primero" onCerrar={() => setPrimero(false)}>
            <button type="button" onClick={() => setSegundo(true)}>
              Abrir segundo
            </button>
          </Modal>
          <Modal abierto={segundo} titulo="Segundo" onCerrar={() => setSegundo(false)} pie={<button type="button">Ok</button>}>
            <p>Contenido del segundo</p>
          </Modal>
        </main>
      );
    }
    const { container } = render(<Apilados />);
    const abrirPrimero = screen.getByRole('button', { name: 'Abrir primero' });
    await userEvent.click(abrirPrimero);
    const abrirSegundo = screen.getByRole('button', { name: 'Abrir segundo' });
    expect(abrirSegundo).toHaveFocus();
    await userEvent.click(abrirSegundo);

    const primero = screen.getByRole('dialog', { name: 'Primero' });
    const segundo = screen.getByRole('dialog', { name: 'Segundo' });
    expect(primero.closest('[inert]')).not.toBeNull();
    expect(segundo.closest('[inert]')).toBeNull();
    expect(container).toHaveAttribute('inert');

    await userEvent.keyboard('{Escape}');
    expect(screen.queryByRole('dialog', { name: 'Segundo' })).not.toBeInTheDocument();
    expect(screen.getByRole('dialog', { name: 'Primero' })).toBeInTheDocument();
    expect(primero.closest('[inert]')).toBeNull();
    expect(container).toHaveAttribute('inert');
    expect(abrirSegundo).toHaveFocus();

    await userEvent.keyboard('{Escape}');
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(container).not.toHaveAttribute('inert');
    expect(abrirPrimero).toHaveFocus();
  });

  it('si el disparador desapareció mientras estaba abierto, el foco va al <main>', async () => {
    function BorraDisparador() {
      const [abierto, setAbierto] = useState(false);
      const [existe, setExiste] = useState(true);
      return (
        <main>
          <h1>Lista</h1>
          {existe && (
            <button type="button" onClick={() => setAbierto(true)}>
              Eliminar fila
            </button>
          )}
          <Modal
            abierto={abierto}
            titulo="Confirmar"
            onCerrar={() => setAbierto(false)}
            pie={
              <button
                type="button"
                onClick={() => {
                  setExiste(false);
                  setAbierto(false);
                }}
              >
                Eliminar
              </button>
            }
          >
            <p>¿Seguro?</p>
          </Modal>
        </main>
      );
    }
    render(<BorraDisparador />);
    await userEvent.click(screen.getByRole('button', { name: 'Eliminar fila' }));
    await userEvent.click(screen.getByRole('button', { name: 'Eliminar' }));
    expect(screen.getByRole('main')).toHaveFocus();
  });
});
