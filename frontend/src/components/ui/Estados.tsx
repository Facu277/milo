import { Inbox, LoaderCircle, RotateCw, type LucideIcon } from 'lucide-react';
import type { ReactNode } from 'react';
import { aApiError } from '../../api/errors';
import { Alert } from './Alert';
import { Button } from './Button';
import { IlustracionMarca } from './Ilustracion';

export function Cargando({ texto = 'Cargando…' }: { texto?: string }) {
  return (
    <div role="status" className="flex items-center justify-center gap-3 py-12 text-md text-primary/75">
      <LoaderCircle className="size-6 animate-spin text-accent-strong" aria-hidden />
      {texto}
    </div>
  );
}

/**
 * Estado vacío (MASTER §5): ilustración de marca, título, una frase de ayuda (children) y,
 * opcionalmente, una acción.
 */
export function Vacio({ titulo, children, icono = Inbox, accion }: { titulo: string; children?: ReactNode; icono?: LucideIcon; accion?: ReactNode }) {
  return (
    <div className="flex flex-col items-center justify-center gap-3 rounded-card border border-dashed border-borde-fuerte bg-white px-6 py-10 text-center">
      <IlustracionMarca icono={icono} />
      <p className="mt-1 text-xl font-bold text-primary">{titulo}</p>
      {children && <div className="max-w-md text-md text-primary/75">{children}</div>}
      {accion && <div className="mt-2">{accion}</div>}
    </div>
  );
}

/** Muestra el {@code detail} del ProblemDetail (o el mensaje normalizado del error). */
export function ErrorAlert({ error, titulo, reintentar, className }: { error: unknown; titulo?: string; reintentar?: () => void; className?: string }) {
  if (!error) return null;
  const e = aApiError(error);
  return (
    <Alert tipo="peligro" titulo={titulo ?? (e.status === 429 ? 'Demasiados intentos' : e.titulo)} className={className}>
      <p>{e.message}</p>
      {reintentar && (
        <Button variante="secundario" tamanio="sm" className="mt-3" icono={<RotateCw className="size-4" aria-hidden />} onClick={reintentar}>
          Reintentar
        </Button>
      )}
    </Alert>
  );
}

/** Patrón carga / error / vacío / contenido para una query de React Query. */
export function EstadoConsulta<T>({
  consulta,
  vacio,
  esVacio,
  children,
}: {
  consulta: { isPending: boolean; error: unknown; data: T | undefined; refetch: () => unknown };
  vacio?: ReactNode;
  esVacio?: (data: T) => boolean;
  children: (data: T) => ReactNode;
}) {
  if (consulta.isPending) return <Cargando />;
  if (consulta.error || consulta.data === undefined) {
    return <ErrorAlert error={consulta.error} reintentar={() => void consulta.refetch()} />;
  }
  const data = consulta.data;
  const vacia = esVacio ? esVacio(data) : Array.isArray(data) && data.length === 0;
  if (vacia && vacio) return <>{vacio}</>;
  return <>{children(data)}</>;
}
