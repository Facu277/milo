import { Menu, X } from 'lucide-react';
import { useLayoutEffect, useRef, useState } from 'react';
import { Link, NavLink, Outlet, useLocation, useNavigate, useNavigationType } from 'react-router-dom';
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
 *
 * Al cambiar de vista (PUSH/REPLACE) la página vuelve arriba: sin esto, BrowserRouter conserva
 * el scroll de la vista anterior y la nueva se abría a mitad de página. En POP (atrás/adelante)
 * no se toca, para no pelear con la restauración del navegador.
 */
export function AppLayout() {
  const { usuario, cerrarSesion } = useAuth();
  const navigate = useNavigate();
  const { pathname } = useLocation();
  const tipoNavegacion = useNavigationType();
  useLayoutEffect(() => {
    if (tipoNavegacion !== 'POP') window.scrollTo({ top: 0, left: 0, behavior: 'instant' });
  }, [pathname, tipoNavegacion]);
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
    ? `${menuAbierto ? 'flex' : 'hidden'} sobre-oscuro fixed inset-x-0 top-header z-40 max-h-[calc(100dvh-var(--spacing-header))] flex-col gap-0.5 overflow-y-auto bg-primary p-3 shadow-card-hover lg:bottom-0 lg:right-auto lg:flex lg:max-h-none lg:w-sidebar lg:px-3 lg:py-6 lg:shadow-none`
    : 'hidden md:flex md:min-w-0 md:flex-1 md:items-center md:gap-1 md:self-stretch';

  return (
    <div className="flex min-h-screen flex-col">
      <a
        href="#contenido"
        className="sr-only focus:not-sr-only focus:fixed focus:left-3 focus:top-3 focus:z-[60] focus:rounded-control focus:bg-white focus:px-4 focus:py-3 focus:font-semibold focus:text-primary focus:shadow-card-hover"
      >
        Saltar al contenido
      </a>
      <header className="fixed inset-x-0 top-0 z-40 h-header border-b border-borde bg-white text-primary" onKeyDown={cerrarMenuConEscape}>
        <div className={`mx-auto flex h-full items-center gap-3 px-4 sm:gap-6 sm:px-6 ${conSidebar ? '' : 'max-w-300 lg:px-8'}`}>
          <Link to="/" className="flex shrink-0 items-baseline gap-1 rounded-control font-display text-3xl font-extrabold tracking-tight">
            Milo
            <span aria-hidden className="inline-block size-2 rounded-xs bg-accent" />
          </Link>

          <nav id="nav-principal" aria-label="Principal" className={claseNav}>
            {conSidebar && usuario?.negocioNombre && (
              <p className="mb-4 hidden px-3 font-display text-lg font-bold leading-snug text-white lg:block">{usuario.negocioNombre}</p>
            )}
            {itemsHeader.map((i) => {
              return (
                <NavLink
                  key={i.a}
                  to={i.a}
                  end={i.fin}
                  onClick={() => setMenuAbierto(false)}
                  className={({ isActive }) =>
                    conSidebar
                      ? `relative flex min-h-11 w-full items-center rounded-control px-3 py-2 text-md font-semibold transition-colors ${
                          isActive ? 'bg-white/10 text-white' : 'text-white/75 hover:bg-white/5 hover:text-white'
                        }`
                      : `relative inline-flex h-full shrink-0 items-center px-2 text-sm font-semibold transition-colors lg:text-md ${
                          isActive ? 'text-primary' : 'text-primary/70 hover:text-primary'
                        }`
                  }
                >
                  {({ isActive }) => (
                    <>
                      {i.texto}
                      {isActive && (
                        <span aria-hidden className={conSidebar ? 'absolute inset-y-2.5 left-0 w-0.5 rounded-full bg-accent' : 'absolute inset-x-2 bottom-0 h-0.5 bg-accent'} />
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
                  <span className="block max-w-64 truncate text-xs text-primary/75">
                    {ETIQUETA_ROL[usuario.rol]}
                    {usuario.negocioNombre ? ` en ${usuario.negocioNombre}` : ''}
                  </span>
                </span>
                {conMenu && (
                  <button
                    ref={botonMenu}
                    type="button"
                    className="inline-flex min-h-11 items-center gap-2 rounded-control px-3 text-md font-semibold text-primary hover:bg-primary/5 lg:hidden"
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
                  className="inline-flex min-h-11 items-center rounded-control border border-borde-fuerte px-4 text-md font-semibold text-primary transition-colors hover:border-primary/40 hover:bg-primary/5"
                >
                  Salir
                </button>
              </>
            ) : (
              <>
                <NavLink to="/login" className="hidden min-h-11 items-center rounded-control px-3 text-md font-semibold text-primary/80 hover:text-primary sm:inline-flex">
                  Ingresar
                </NavLink>
                <NavLink to="/registro" className="inline-flex min-h-11 items-center rounded-control bg-primary px-4 text-md font-semibold text-white transition-colors hover:bg-primary/90">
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
          {/* Animación 1 (vista-entrar): la vista nueva entra al navegar; key = ruta. */}
          <div key={pathname} className="animate-vista-entrar">
            <Outlet />
          </div>
        </main>
        <footer className="border-t border-borde">
          <div className="mx-auto flex max-w-300 flex-wrap items-center justify-between gap-3 px-4 py-6 text-sm text-primary/75 sm:px-6 lg:px-8">
            <p>Milo es un MVP educativo: los pagos y los emails son simulados. La atención es siempre en el local.</p>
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
