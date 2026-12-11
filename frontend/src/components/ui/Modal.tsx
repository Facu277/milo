import { X } from 'lucide-react';
import { useEffect, useId, useLayoutEffect, useRef, type ReactNode } from 'react';
import { createPortal } from 'react-dom';
import { apilarDialogo, desapilarDialogo, esDialogoSuperior } from './fondoInerte';

const ENFOCABLES =
  'a[href], button:not([disabled]), input:not([disabled]):not([type="hidden"]), select:not([disabled]), textarea:not([disabled]), iframe, [tabindex]:not([tabindex="-1"])';

/** Si el disparador ya no existe (p. ej. se eliminó la fila), el foco va al contenido principal. */
function devolverFoco(previo: HTMLElement | null): void {
  if (previo?.isConnected && !previo.closest('[inert]')) {
    previo.focus();
    return;
  }
  const principal = document.getElementById('contenido') ?? document.querySelector<HTMLElement>('main');
  if (!principal) return;
  if (!principal.hasAttribute('tabindex')) principal.setAttribute('tabindex', '-1');
  principal.focus();
}

/**
 * Diálogo modal accesible: role="dialog", aria-modal, foco inicial dentro, Tab no sale del
 * diálogo, Escape cierra y el foco vuelve al elemento que lo abrió.
 *
 * Se monta en un portal sobre {@code <body>} y, mientras está abierto, el resto de la app queda
 * con {@code inert} (ver fondoInerte.ts): el modo navegación del lector de pantalla no lee el
 * fondo. Con diálogos apilados solo el de más arriba atiende Escape y la trampa de foco.
 */
export function Modal({
  abierto,
  titulo,
  onCerrar,
  children,
  pie,
  tono = 'normal',
}: {
  abierto: boolean;
  titulo: string;
  onCerrar: () => void;
  children: ReactNode;
  pie?: ReactNode;
  tono?: 'normal' | 'peligro';
}) {
  const idTitulo = useId();
  const ref = useRef<HTMLDivElement>(null);
  const capaRef = useRef<HTMLDivElement>(null);
  // onCerrar suele ser una función inline: guardarla en una ref evita que cada render del padre
  // vuelva a correr el efecto (eso devolvía el foco al disparador y lo reubicaba en el primer
  // campo, p. ej. a mitad de tipear la contraseña en "Suprimir mis datos").
  const onCerrarRef = useRef(onCerrar);
  useLayoutEffect(() => {
    onCerrarRef.current = onCerrar;
  });

  useEffect(() => {
    if (!abierto) return;
    const previo = document.activeElement as HTMLElement | null;
    const nodo = ref.current;
    const capa = capaRef.current;
    if (capa) apilarDialogo(capa);
    const enfocable = nodo?.querySelector<HTMLElement>('input:not([disabled]), textarea:not([disabled]), select:not([disabled]), button:not([data-cerrar]):not([disabled])');
    (enfocable ?? nodo)?.focus();
    const onKey = (e: KeyboardEvent) => {
      if (!esDialogoSuperior(capa)) return;
      if (e.key === 'Escape') {
        onCerrarRef.current();
        return;
      }
      // Trampa de foco: Tab y Shift+Tab ciclan dentro del diálogo.
      if (e.key !== 'Tab' || !nodo) return;
      const enfocables = [...nodo.querySelectorAll<HTMLElement>(ENFOCABLES)].filter((el) => el.tabIndex >= 0 && !el.closest('[hidden]') && !el.classList.contains('hidden'));
      const primero = enfocables[0];
      const ultimo = enfocables[enfocables.length - 1];
      if (!primero || !ultimo) {
        e.preventDefault();
        nodo.focus();
        return;
      }
      const activo = document.activeElement;
      if (e.shiftKey && (activo === primero || activo === nodo || !nodo.contains(activo))) {
        e.preventDefault();
        ultimo.focus();
      } else if (!e.shiftKey && (activo === ultimo || !nodo.contains(activo))) {
        e.preventDefault();
        primero.focus();
      }
    };
    document.addEventListener('keydown', onKey);
    return () => {
      document.removeEventListener('keydown', onKey);
      // Primero se restaura el fondo (el disparador puede estar dentro de lo que era inerte).
      if (capa) desapilarDialogo(capa);
      devolverFoco(previo);
    };
  }, [abierto]);

  if (!abierto) return null;
  return createPortal(
    <div ref={capaRef} className="fixed inset-0 z-50 flex items-end justify-center bg-primary/60 p-0 sm:items-center sm:p-4" onMouseDown={(e) => e.target === e.currentTarget && onCerrar()}>
      <div
        ref={ref}
        role="dialog"
        aria-modal="true"
        aria-labelledby={idTitulo}
        tabIndex={-1}
        className={`max-h-[92vh] w-full max-w-lg animate-aparecer overflow-y-auto rounded-t-card bg-white shadow-card-hover sm:rounded-card ${tono === 'peligro' ? 'border-t-4 border-danger' : 'border-t-4 border-accent'}`}
      >
        <div className="flex items-start justify-between gap-4 border-b border-borde px-5 py-4 sm:px-6">
          <h2 id={idTitulo} className="pt-1.5 text-xl font-bold text-primary">
            {titulo}
          </h2>
          <button type="button" data-cerrar onClick={onCerrar} className="inline-flex size-11 shrink-0 items-center justify-center rounded-control text-primary/75 transition-colors hover:bg-primary/5 hover:text-primary" aria-label="Cerrar">
            <X className="size-6" aria-hidden />
          </button>
        </div>
        <div className="space-y-4 px-5 py-5 sm:px-6">{children}</div>
        {pie && <div className="flex flex-col gap-3 border-t border-borde bg-base/60 px-5 py-4 sm:flex-row sm:flex-wrap sm:justify-end sm:px-6 [&>*]:w-full sm:[&>*]:w-auto">{pie}</div>}
      </div>
    </div>,
    document.body,
  );
}
