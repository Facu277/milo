import { CalendarCheck, LogOut, Menu, X } from 'lucide-react';
import { useRef, useState } from 'react';
import { Link, NavLink, Outlet, useNavigate } from 'react-router-dom';
import { useAuth } from '../../auth/useAuth';
import { CON_SIDEBAR, ETIQUETA_ROL, MAX_NAV_INFERIOR, NAV } from './navegacion';
import { NavegacionInferior } from './NavegacionInferior';

/**
 * Layout de la app (MASTER §5):
 * - Header fijo con logo, links del rol (portal, cliente y empleado: ≤ 5) y usuario/salir.
 * - Admin y owner: barra lateral en ≥ lg (la misma <nav> "Principal" del header, posicionada a
 *   la izquierda) y menú desplegable en < lg si hay más de 5 destinos.
 * - Móvil: barra inferior con hasta 5 destinos (< md; < lg en los paneles con barra lateral).
 * El contenido compensa el alto del header, la barra inferior y la barra lateral.
 */
export function AppLayout() {
  const { usuario, cerrarSesion } = useAuth();
  const navigate = useNavigate();
  const [menuAbierto, setMenuAbierto] = useState(false);
  const botonMenu = useRef<HTMLButtonElement>(null);
  const clave = usuario?.rol ?? 'PUBLICO';
  const items = NAV[clave];
  const conSidebar = CON_SIDEBAR.has(clave);
  // Destinos que no entran en la barra inferior: se ofrecen en el menú desplegable (< lg).
  const conMenu = conSidebar && items.length > MAX_NAV_INFERIOR;
  // En el portal, Ingresar / Crear cuenta van a la derecha del header como acciones.
  const itemsHeader = usuario ? items : items.filter((i) => i.a !== '/login' && i.a !== '/registro');

  const salir = () => {
    cerrarSesion();
    navigate('/login', { replace: true });
  };

  const cerrarMenuConEscape = (e: React.KeyboardEvent) => {
    if (e.key === 'Escape' && menuAbierto) {
      setMenuAbierto(false);
      botonMenu.current?.focus();
    }
  };

  const claseNav = conSidebar
    ? `${menuAbierto ? 'flex' : 'hidden'} fixed inset-x-0 top-header z-40 max-h-[calc(100dvh-var(--spacing-header))] flex-col gap-1 overflow-y-auto border-t border-white/10 bg-primary p-3 shadow-card-hover lg:bottom-0 lg:right-auto lg:flex lg:max-h-none lg:w-sidebar lg:border-r lg:border-t-0 lg:p-4 lg:shadow-none`
    : 'hidden md:flex md:min-w-0 md:flex-1 md:items-center md:gap-1';

  return (
    <div className="flex min-h-screen flex-col">
      <a
        href="#contenido"
        className="sr-only focus:not-sr-only focus:fixed focus:left-3 focus:top-3 focus:z-[60] focus:rounded-control focus:bg-white focus:px-4 focus:py-3 focus:font-semibold focus:text-primary focus:shadow-card-hover"
      >
        Saltar al contenido
      </a>
      <header className="sobre-oscuro fixed inset-x-0 top-0 z-40 h-header bg-primary text-white shadow-md" onKeyDown={cerrarMenuConEscape}>
        <div className={`mx-auto flex h-full items-center gap-3 px-4 sm:gap-4 ${conSidebar ? '' : 'max-w-300'}`}>
          <Link to="/" className="flex shrink-0 items-center gap-2.5 rounded-control text-2xl font-extrabold tracking-tight">
            <span className="flex size-9 items-center justify-center rounded-control bg-linear-to-br from-accent to-secondary shadow-sm" aria-hidden>
              <CalendarCheck className="size-5 text-primary" strokeWidth={2.5} />
            </span>
            Milo
          </Link>

          <nav id="nav-principal" aria-label="Principal" className={claseNav}>
            {conSidebar && usuario?.negocioNombre && (
              <p className="mb-2 hidden px-3 text-sm text-white/75 lg:block">
                Panel de <span className="font-semibold text-white">{usuario.negocioNombre}</span>
              </p>
            )}
            {itemsHeader.map((i) => {
              const Icono = i.icono;
              return (
                <NavLink
                  key={i.a}
                  to={i.a}
                  end={i.fin}
                  onClick={() => setMenuAbierto(false)}
                  className={({ isActive }) =>
                    `relative inline-flex min-h-11 shrink-0 items-center gap-2.5 rounded-control px-3 py-2 font-semibold transition-colors ${
                      isActive ? 'bg-white/15 text-white' : 'text-white/80 hover:bg-white/10 hover:text-white'
                    } ${conSidebar ? 'w-full text-md' : 'text-sm lg:text-md'}`
                  }
                >
                  {({ isActive }) => (
                    <>
                      {conSidebar && <Icono className={`size-5 shrink-0 ${isActive ? 'text-accent' : ''}`} aria-hidden />}
                      {i.texto}
                      {isActive && (
                        <span
                          aria-hidden
                          className={conSidebar ? 'absolute inset-y-2 left-0 w-1 rounded-full bg-accent' : 'absolute inset-x-3 -bottom-0.5 h-0.5 rounded-full bg-accent'}
                        />
                      )}
                    </>
                  )}
                </NavLink>
              );
            })}
          </nav>

          <div className="ml-auto flex shrink-0 items-center gap-2">
            {usuario ? (
              <>
                <span className={`hidden text-right leading-tight ${conSidebar ? 'sm:block' : 'lg:block'}`}>
                  <span className="block max-w-48 truncate text-sm font-semibold">{usuario.nombre}</span>
                  <span className="block max-w-48 truncate text-xs text-white/75">
                    {ETIQUETA_ROL[usuario.rol]}
                    {usuario.negocioNombre ? ` · ${usuario.negocioNombre}` : ''}
                  </span>
                </span>
                {conMenu && (
                  <button
                    ref={botonMenu}
                    type="button"
                    className="inline-flex min-h-11 items-center gap-2 rounded-control px-3 text-md font-semibold text-white hover:bg-white/10 lg:hidden"
                    aria-expanded={menuAbierto}
                    aria-controls="nav-principal"
                    onClick={() => setMenuAbierto((v) => !v)}
                  >
                    {menuAbierto ? <X className="size-5" aria-hidden /> : <Menu className="size-5" aria-hidden />}
                    Menú
                  </button>
                )}
                <button
                  type="button"
                  onClick={salir}
                  className="inline-flex min-h-11 items-center gap-2 rounded-control border border-white/25 px-3 text-md font-semibold text-white transition-colors hover:bg-white/10"
                >
                  <LogOut className="size-5" aria-hidden />
                  Salir
                </button>
              </>
            ) : (
              <>
                <NavLink to="/login" className="hidden min-h-11 items-center rounded-control px-3 text-md font-semibold text-white/90 hover:bg-white/10 hover:text-white sm:inline-flex">
                  Ingresar
                </NavLink>
                <NavLink to="/registro" className="inline-flex min-h-11 items-center rounded-control bg-accent px-4 text-md font-semibold text-primary transition-colors hover:bg-accent/85">
                  Crear cuenta
                </NavLink>
              </>
            )}
          </div>
        </div>
      </header>

      <div className={`flex flex-1 flex-col pt-header ${conSidebar ? 'pb-nav-inferior lg:pb-0 lg:pl-sidebar' : 'pb-nav-inferior md:pb-0'}`}>
        {/* tabIndex -1: destino del skip link y del foco cuando un diálogo se cierra y su disparador ya no existe. */}
        <main id="contenido" tabIndex={-1} className="mx-auto w-full max-w-300 flex-1 px-4 py-6 focus:outline-none sm:px-6 sm:py-8 lg:px-8">
          <Outlet />
        </main>
        <footer className="border-t border-borde bg-white">
          <div className="mx-auto flex max-w-300 flex-wrap items-center justify-between gap-3 px-4 py-5 text-sm text-primary/75 sm:px-6 lg:px-8">
            <p>Milo · MVP educativo · Pagos y emails simulados · Atención 100 % presencial en el local.</p>
            <Link to="/politica-de-privacidad" className="font-semibold text-secondary-strong underline underline-offset-2">
              Política de Privacidad (Ley 25.326)
            </Link>
          </div>
        </footer>
      </div>

      <NavegacionInferior items={items} ocultarDesde={conSidebar ? 'lg' : 'md'} />
    </div>
  );
}
