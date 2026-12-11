import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { api } from '../../api/client';
import { CLAUSULA_AAIP } from '../../components/ui/Legal';
import { renderConProveedores } from '../../test/utils';
import { RegistroClientePage } from './RegistroClientePage';

describe('<RegistroClientePage /> — consentimiento Ley 25.326', () => {
  it('el checkbox de consentimiento arranca sin marcar y bloquea el envío', async () => {
    const post = vi.spyOn(api, 'post');
    renderConProveedores(<RegistroClientePage />);
    const consentimiento = screen.getByRole('checkbox', { name: /política de privacidad/i });
    expect(consentimiento).not.toBeChecked();
    expect(consentimiento).toBeRequired();

    await userEvent.click(screen.getByRole('button', { name: /crear cuenta/i }));
    expect(screen.getByText(/tenés que aceptar la política de privacidad/i)).toBeInTheDocument();
    expect(post).not.toHaveBeenCalled();
    post.mockRestore();
  });

  it('muestra la cláusula AAIP 14/2018 textual al pie', () => {
    renderConProveedores(<RegistroClientePage />);
    expect(screen.getByText(CLAUSULA_AAIP)).toBeInTheDocument();
  });

  it('con el consentimiento marcado envía aceptoLey25326=true', async () => {
    const post = vi.spyOn(api, 'post').mockRejectedValue(new Error('sin backend'));
    renderConProveedores(<RegistroClientePage />);
    await userEvent.type(screen.getByLabelText(/nombre completo/i), 'Ana Gómez');
    await userEvent.type(screen.getByLabelText(/^email/i), 'ana@example.com');
    await userEvent.type(screen.getByLabelText(/teléfono/i), '+54 11 5555-1234');
    await userEvent.type(screen.getByLabelText(/^contraseña/i), 'Segura123!');
    await userEvent.click(screen.getByRole('checkbox', { name: /política de privacidad/i }));
    await userEvent.click(screen.getByRole('button', { name: /crear cuenta/i }));
    expect(post).toHaveBeenCalledWith('/auth/registro-cliente', expect.objectContaining({ aceptoLey25326: true, email: 'ana@example.com' }));
    post.mockRestore();
  });

  it('el link a la Política de Privacidad avisa que se abre en una pestaña nueva y conserva rel="noopener noreferrer"', () => {
    renderConProveedores(<RegistroClientePage />);
    const link = screen.getByRole('link', { name: 'Política de Privacidad (se abre en una pestaña nueva)' });
    expect(link).toHaveAttribute('target', '_blank');
    expect(link).toHaveAttribute('rel', 'noopener noreferrer');
    // El ícono es decorativo: el aviso lo da el texto para lectores de pantalla.
    expect(link.querySelector('svg')).toHaveAttribute('aria-hidden', 'true');
  });

  it('ningún link con target="_blank" queda sin aviso ni rel seguro', () => {
    renderConProveedores(<RegistroClientePage />);
    const nuevos = [...document.querySelectorAll('a[target="_blank"]')];
    expect(nuevos.length).toBeGreaterThan(0);
    for (const a of nuevos) {
      expect(a.textContent).toMatch(/se abre en una pestaña nueva/);
      expect(a.getAttribute('rel')).toContain('noopener');
    }
  });
});

