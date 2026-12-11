import { Inbox, LoaderCircle, RotateCw } from 'lucide-react';
import type { ReactNode } from 'react';
import { aApiError } from '../../api/errors';
import { Alert } from './Alert';
import { Button } from './Button';

export function Cargando({ texto = 'Cargando…' }: { texto?: string }) {
  return (
    <div role="status" className="flex items-center justify-center gap-2 py-10 text-sm text-primary/70">
      <LoaderCircle className="size-5 animate-spin" aria-hidden />
      {texto}
    </div>
  );
}

export function Vacio({ titulo, children }: { titulo: string; children?: ReactNode }) {
  return (
    <div className="flex flex-col items-center justify-center gap-2 rounded-xl border border-dashed border-primary/20 bg-white px-6 py-10 text-center">
      <Inbox className="size-8 text-primary/40" aria-hidden />
      <p className="font-medium text-primary">{titulo}</p>
      {children && <div className="text-sm text-primary/70">{children}</div>}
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
        <Button variante="secundario" tamanio="sm" className="mt-2" icono={<RotateCw className="size-4" aria-hidden />} onClick={reintentar}>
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
