import { CalendarCheck, LogOut, Menu } from 'lucide-react';
import { useState } from 'react';
import { Link, NavLink, Outlet, useNavigate } from 'react-router-dom';
import type { Rol } from '../../api/types';
import { useAuth } from '../../auth/useAuth';

interface ItemNav {
  a: string;
  texto: string;
  fin?: boolean;
}

const NAV: Record<Rol | 'PUBLICO', ItemNav[]> = {
  PUBLICO: [
    { a: '/', texto: 'Reservar turno', fin: true },
    { a: '/registro-negocio', texto: 'Registrá tu negocio' },
  ],
  CLIENTE: [
    { a: '/', texto: 'Reservar turno', fin: true },
    { a: '/mis-turnos', texto: 'Mis turnos' },
    { a: '/bandeja', texto: 'Emails' },
    { a: '/privacidad', texto: 'Mis datos' },
  ],
  ADMIN: [
    { a: '/admin', texto: 'Métricas', fin: true },
    { a: '/admin/turnos', texto: 'Turnos' },
    { a: '/admin/servicios', texto: 'Servicios' },
    { a: '/admin/empleados', texto: 'Equipo' },
    { a: '/admin/agendas', texto: 'Agendas' },
    { a: '/admin/clientes', texto: 'Clientes' },
    { a: '/admin/negocio', texto: 'Negocio' },
    { a: '/bandeja', texto: 'Emails' },
    { a: '/empleado', texto: 'Mi agenda' },
  ],
  EMPLEADO: [
    { a: '/empleado', texto: 'Mis turnos', fin: true },
    { a: '/empleado/disponibilidad', texto: 'Mi disponibilidad' },
  ],
  OWNER: [
    { a: '/owner', texto: 'Métricas globales', fin: true },
    { a: '/owner/negocios', texto: 'Negocios' },
    { a: '/bandeja', texto: 'Auditoría de emails' },
  ],
};

const ETIQUETA_ROL: Record<Rol, string> = {
  OWNER: 'Owner',
  ADMIN: 'Admin',
  EMPLEADO: 'Empleado',
  CLIENTE: 'Cliente',
};

export function AppLayout() {
  const { usuario, cerrarSesion } = useAuth();
  const navigate = useNavigate();
  const [menuAbierto, setMenuAbierto] = useState(false);
  const items = NAV[usuario?.rol ?? 'PUBLICO'];

  const salir = () => {
    cerrarSesion();
    navigate('/login', { replace: true });
  };

  return (
    <div className="flex min-h-screen flex-col">
      <a href="#contenido" className="sr-only focus:not-sr-only focus:absolute focus:left-2 focus:top-2 focus:z-50 focus:rounded focus:bg-white focus:px-3 focus:py-2">
        Saltar al contenido
      </a>
      <header className="bg-primary text-white">
        <div className="mx-auto flex max-w-7xl items-center gap-4 px-4 py-3">
          <Link to="/" className="flex items-center gap-2 text-xl font-bold">
            <CalendarCheck className="size-6 text-accent" aria-hidden />
            Milo
          </Link>
          <button
            type="button"
            className="ml-auto rounded p-1.5 hover:bg-white/10 md:hidden"
            aria-expanded={menuAbierto}
            aria-controls="nav-principal"
            aria-label="Abrir menú"
            onClick={() => setMenuAbierto((v) => !v)}
          >
            <Menu className="size-6" aria-hidden />
          </button>
          <nav id="nav-principal" aria-label="Principal" className={`${menuAbierto ? 'flex' : 'hidden'} absolute left-0 right-0 top-14 z-40 flex-col gap-1 bg-primary p-3 md:static md:flex md:flex-1 md:flex-row md:flex-wrap md:p-0`}>
            {items.map((i) => (
              <NavLink
                key={i.a}
                to={i.a}
                end={i.fin}
                onClick={() => setMenuAbierto(false)}
                className={({ isActive }) =>
                  `rounded-md px-3 py-1.5 text-sm font-medium ${isActive ? 'bg-white/15 text-white' : 'text-white/80 hover:bg-white/10 hover:text-white'}`
                }
              >
                {i.texto}
              </NavLink>
            ))}
            <div className="mt-2 flex items-center gap-2 border-t border-white/15 pt-2 md:ml-auto md:mt-0 md:border-0 md:pt-0">
              {usuario ? (
                <>
                  <span className="text-right text-xs leading-tight">
                    <span className="block font-semibold">{usuario.nombre}</span>
                    <span className="text-white/70">
                      {ETIQUETA_ROL[usuario.rol]}
                      {usuario.negocioNombre ? ` · ${usuario.negocioNombre}` : ''}
                    </span>
                  </span>
                  <button type="button" onClick={salir} className="inline-flex items-center gap-1 rounded-md px-2 py-1.5 text-sm text-white/90 hover:bg-white/10">
                    <LogOut className="size-4" aria-hidden />
                    Salir
                  </button>
                </>
              ) : (
                <>
                  <NavLink to="/login" className="rounded-md px-3 py-1.5 text-sm font-medium text-white/90 hover:bg-white/10">
                    Ingresar
                  </NavLink>
                  <NavLink to="/registro" className="rounded-md bg-accent px-3 py-1.5 text-sm font-semibold text-primary hover:bg-accent/85">
                    Crear cuenta
                  </NavLink>
                </>
              )}
            </div>
          </nav>
        </div>
      </header>
      {/* tabIndex -1: destino del skip link y del foco cuando un diálogo se cierra y su disparador ya no existe. */}
      <main id="contenido" tabIndex={-1} className="mx-auto w-full max-w-7xl flex-1 px-4 py-6 focus:outline-none">
        <Outlet />
      </main>
      <footer className="border-t border-primary/10 bg-white">
        <div className="mx-auto flex max-w-7xl flex-wrap items-center justify-between gap-2 px-4 py-4 text-xs text-primary/70">
          <p>Milo · MVP educativo · Pagos y emails simulados · Atención 100 % presencial en el local.</p>
          <Link to="/politica-de-privacidad" className="text-secondary-strong underline">
            Política de Privacidad (Ley 25.326)
          </Link>
        </div>
      </footer>
    </div>
  );
}
