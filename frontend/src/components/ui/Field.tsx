import { useId, type InputHTMLAttributes, type ReactNode, type SelectHTMLAttributes, type TextareaHTMLAttributes } from 'react';

const CONTROL =
  'mt-1 block w-full rounded-lg border border-primary/25 bg-white px-3 py-2 text-sm text-primary placeholder:text-primary/40 focus:border-secondary-strong focus:outline-none focus:ring-2 focus:ring-secondary/40 disabled:bg-primary/5 aria-[invalid=true]:border-danger';

interface Base {
  etiqueta: ReactNode;
  ayuda?: ReactNode;
  error?: string | undefined;
}

function Envoltorio({ id, etiqueta, ayuda, error, requerido, children }: Base & { id: string; requerido?: boolean | undefined; children: ReactNode }) {
  return (
    <div>
      <label htmlFor={id} className="block text-sm font-medium text-primary">
        {etiqueta}
        {requerido && <span className="text-danger-strong"> *</span>}
      </label>
      {children}
      {ayuda && !error && (
        <p id={`${id}-ayuda`} className="mt-1 text-xs text-primary/60">
          {ayuda}
        </p>
      )}
      {error && (
        <p id={`${id}-error`} className="mt-1 text-xs font-medium text-danger-strong">
          {error}
        </p>
      )}
    </div>
  );
}

function describedBy(id: string, ayuda: unknown, error: unknown) {
  return error ? `${id}-error` : ayuda ? `${id}-ayuda` : undefined;
}

export function Input({ etiqueta, ayuda, error, id, ...rest }: Base & InputHTMLAttributes<HTMLInputElement>) {
  const auto = useId();
  const cid = id ?? auto;
  return (
    <Envoltorio id={cid} etiqueta={etiqueta} ayuda={ayuda} error={error} requerido={rest.required}>
      <input id={cid} className={CONTROL} aria-invalid={error ? true : undefined} aria-describedby={describedBy(cid, ayuda, error)} {...rest} />
    </Envoltorio>
  );
}

export function Textarea({ etiqueta, ayuda, error, id, ...rest }: Base & TextareaHTMLAttributes<HTMLTextAreaElement>) {
  const auto = useId();
  const cid = id ?? auto;
  return (
    <Envoltorio id={cid} etiqueta={etiqueta} ayuda={ayuda} error={error} requerido={rest.required}>
      <textarea id={cid} className={CONTROL} rows={3} aria-invalid={error ? true : undefined} aria-describedby={describedBy(cid, ayuda, error)} {...rest} />
    </Envoltorio>
  );
}

export function Select({ etiqueta, ayuda, error, id, children, ...rest }: Base & SelectHTMLAttributes<HTMLSelectElement>) {
  const auto = useId();
  const cid = id ?? auto;
  return (
    <Envoltorio id={cid} etiqueta={etiqueta} ayuda={ayuda} error={error} requerido={rest.required}>
      <select id={cid} className={CONTROL} aria-invalid={error ? true : undefined} aria-describedby={describedBy(cid, ayuda, error)} {...rest}>
        {children}
      </select>
    </Envoltorio>
  );
}

export function Checkbox({ etiqueta, error, id, ...rest }: { etiqueta: ReactNode; error?: string | undefined } & InputHTMLAttributes<HTMLInputElement>) {
  const auto = useId();
  const cid = id ?? auto;
  return (
    <div>
      <div className="flex items-start gap-2">
        <input id={cid} type="checkbox" className="mt-0.5 size-4 shrink-0 rounded border-primary/40 accent-primary" aria-invalid={error ? true : undefined} aria-describedby={error ? `${cid}-error` : undefined} {...rest} />
        <label htmlFor={cid} className="text-sm text-primary">
          {etiqueta}
        </label>
      </div>
      {error && (
        <p id={`${cid}-error`} className="mt-1 text-xs font-medium text-danger-strong">
          {error}
        </p>
      )}
    </div>
  );
}
