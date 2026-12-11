import { AlertCircle } from 'lucide-react';
import { useId, type InputHTMLAttributes, type ReactNode, type SelectHTMLAttributes, type TextareaHTMLAttributes } from 'react';

/*
 * MASTER §5: label visible arriba (nunca solo placeholder), ayuda debajo, error debajo con
 * ícono, alto 52 px. El borde primary/50 llega a 3,1:1 sobre blanco (WCAG 1.4.11).
 */
const CONTROL =
  'mt-2 block w-full min-w-0 min-h-13 rounded-control border border-primary/50 bg-white px-4 py-3 text-md text-primary shadow-xs transition-colors placeholder:text-primary/70 hover:border-primary/70 focus:border-secondary-strong focus:outline-none focus:ring-4 focus:ring-secondary/25 disabled:cursor-not-allowed disabled:bg-primary/5 disabled:text-primary/75 aria-[invalid=true]:border-danger-strong aria-[invalid=true]:ring-danger/15';

interface Base {
  etiqueta: ReactNode;
  ayuda?: ReactNode;
  error?: string | undefined;
}

function MensajeError({ id, children }: { id: string; children: ReactNode }) {
  return (
    <p id={id} className="mt-2 flex items-start gap-1.5 text-sm font-semibold text-danger-strong">
      <AlertCircle className="mt-0.5 size-4 shrink-0" aria-hidden />
      <span>{children}</span>
    </p>
  );
}

function Envoltorio({ id, etiqueta, ayuda, error, requerido, children }: Base & { id: string; requerido?: boolean | undefined; children: ReactNode }) {
  return (
    <div>
      <label htmlFor={id} className="block text-md font-semibold text-primary">
        {etiqueta}
        {requerido && (
          <span className="text-danger-strong" aria-hidden>
            {' '}
            *
          </span>
        )}
      </label>
      {children}
      {ayuda && !error && (
        <p id={`${id}-ayuda`} className="mt-2 text-sm text-primary/75">
          {ayuda}
        </p>
      )}
      {error && <MensajeError id={`${id}-error`}>{error}</MensajeError>}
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
      <textarea id={cid} className={`${CONTROL} min-h-28`} rows={3} aria-invalid={error ? true : undefined} aria-describedby={describedBy(cid, ayuda, error)} {...rest} />
    </Envoltorio>
  );
}

export function Select({ etiqueta, ayuda, error, id, children, ...rest }: Base & SelectHTMLAttributes<HTMLSelectElement>) {
  const auto = useId();
  const cid = id ?? auto;
  return (
    <Envoltorio id={cid} etiqueta={etiqueta} ayuda={ayuda} error={error} requerido={rest.required}>
      <select id={cid} className={`${CONTROL} cursor-pointer pr-10`} aria-invalid={error ? true : undefined} aria-describedby={describedBy(cid, ayuda, error)} {...rest}>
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
      <div className="flex items-start gap-3">
        <input
          id={cid}
          type="checkbox"
          className="mt-0.5 size-6 shrink-0 cursor-pointer rounded-md border-primary/50 accent-accent-strong disabled:cursor-not-allowed"
          aria-invalid={error ? true : undefined}
          aria-describedby={error ? `${cid}-error` : undefined}
          {...rest}
        />
        <label htmlFor={cid} className="cursor-pointer text-md text-primary">
          {etiqueta}
        </label>
      </div>
      {error && <MensajeError id={`${cid}-error`}>{error}</MensajeError>}
    </div>
  );
}
