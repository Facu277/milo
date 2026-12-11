import { ExternalLink } from 'lucide-react';
import { Link } from 'react-router-dom';
import { Checkbox } from './Field';

/** Cláusula obligatoria de la Disposición AAIP N.º 14/2018, textual (docs/04 §2). */
export const CLAUSULA_AAIP =
  'El titular de los datos personales tiene la facultad de ejercer el derecho de acceso a los mismos en forma gratuita a intervalos no inferiores a seis meses, salvo que se acredite un interés legítimo al efecto conforme lo establecido en el artículo 14, inciso 3 de la Ley N.º 25.326. La AGENCIA DE ACCESO A LA INFORMACIÓN PÚBLICA, en su carácter de Órgano de Control de la Ley N.º 25.326, tiene la atribución de atender las denuncias y reclamos que interpongan quienes resulten afectados en sus derechos por incumplimiento de las normas vigentes en materia de protección de datos personales.';

export function ClausulaAaip({ className = '' }: { className?: string }) {
  return (
    <footer className={`border-t border-borde pt-4 text-sm leading-relaxed text-primary/75 ${className}`}>
      <p className="mb-1 font-semibold text-primary">Disposición AAIP N.º 14/2018</p>
      <p>{CLAUSULA_AAIP}</p>
    </footer>
  );
}

/**
 * Consentimiento libre, expreso e informado (Ley 25.326, art. 5): checkbox NO premarcado y
 * obligatorio. Es controlado por el formulario, que debe arrancar con {@code false}.
 */
export function ConsentimientoLey25326({
  checked,
  onChange,
  error,
  contexto = 'cliente',
}: {
  checked: boolean;
  onChange: (v: boolean) => void;
  error?: string | undefined;
  contexto?: 'cliente' | 'negocio';
}) {
  return (
    <div className="rounded-control border border-borde bg-base p-4">
      <Checkbox
        name="aceptoLey25326"
        required
        checked={checked}
        onChange={(e) => onChange(e.target.checked)}
        error={error}
        etiqueta={
          <>
            Leí y acepto la{' '}
            <Link to="/politica-de-privacidad" target="_blank" rel="noopener noreferrer" className="font-semibold text-secondary-strong underline underline-offset-2">
              Política de Privacidad <span className="sr-only">(se abre en una pestaña nueva)</span>
              <ExternalLink className="ml-1 inline size-4 align-text-top" aria-hidden />
            </Link>{' '}
            y presto mi consentimiento libre, expreso e informado para el tratamiento de{' '}
            {contexto === 'negocio' ? 'los datos del negocio y de su administrador' : 'mis datos personales'} conforme a la Ley N.º 25.326
            de Protección de Datos Personales.
          </>
        }
      />
    </div>
  );
}
