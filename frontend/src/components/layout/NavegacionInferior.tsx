import { NavLink } from 'react-router-dom';
import { MAX_NAV_INFERIOR, type ItemNav } from './navegacion';

/**
 * Barra inferior del móvil (MASTER §5): hasta 5 destinos del rol con ícono + texto. NavLink
 * marca el destino actual con aria-current="page" (además del color y del fondo del ícono).
 * `ocultarDesde` indica desde qué ancho se esconde (md para portal/cliente/empleado, lg para
 * los paneles con barra lateral).
 */
export function NavegacionInferior({ items, ocultarDesde = 'md' }: { items: ItemNav[]; ocultarDesde?: 'md' | 'lg' }) {
  const visibles = items.slice(0, MAX_NAV_INFERIOR);
  if (visibles.length === 0) return null;
  return (
    <nav
      aria-label="Accesos rápidos"
      className={`fixed inset-x-0 bottom-0 z-40 border-t border-borde bg-white/95 pb-[env(safe-area-inset-bottom)] shadow-[0_-4px_16px_rgb(15_23_42/0.06)] ${ocultarDesde === 'lg' ? 'lg:hidden' : 'md:hidden'}`}
    >
      <ul className="mx-auto flex max-w-xl">
        {visibles.map((i) => {
          const Icono = i.icono;
          return (
            <li key={i.a} className="min-w-0 flex-1">
              <NavLink
                to={i.a}
                end={i.fin}
                className={({ isActive }) =>
                  `group flex min-h-nav-inferior flex-col items-center justify-center gap-0.5 px-1 py-1.5 text-center text-xs font-semibold leading-tight transition-colors ${
                    isActive ? 'text-accent-strong' : 'text-primary/75 hover:text-primary'
                  }`
                }
              >
                {({ isActive }) => (
                  <>
                    <span className={`flex h-8 w-12 items-center justify-center rounded-full transition-colors ${isActive ? 'bg-accent/15' : 'group-hover:bg-primary/5'}`} aria-hidden>
                      <Icono className="size-5" strokeWidth={isActive ? 2.5 : 2} />
                    </span>
                    <span className="max-w-full truncate">{i.corto ?? i.texto}</span>
                  </>
                )}
              </NavLink>
            </li>
          );
        })}
      </ul>
    </nav>
  );
}
