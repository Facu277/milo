import { UserPlus } from 'lucide-react';
import { useState, type FormEvent } from 'react';
import { Link, Navigate, useLocation, useNavigate } from 'react-router-dom';
import { useRegistroCliente } from '../../api/auth';
import { aApiError } from '../../api/errors';
import { rutaInicioPorRol, useAuth } from '../../auth/useAuth';
import { Button } from '../../components/ui/Button';
import { Card } from '../../components/ui/Card';
import { ErrorAlert } from '../../components/ui/Estados';
import { Input } from '../../components/ui/Field';
import { ClausulaAaip, ConsentimientoLey25326 } from '../../components/ui/Legal';

export function RegistroClientePage() {
  const { usuario, iniciarSesion } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const desde = (location.state as { desde?: string } | null)?.desde;
  const registro = useRegistroCliente();
  const [form, setForm] = useState({ nombreCompleto: '', email: '', telefono: '', dni: '', password: '' });
  // Consentimiento expreso: el checkbox arranca SIEMPRE sin marcar.
  const [acepto, setAcepto] = useState(false);
  const [errorConsentimiento, setErrorConsentimiento] = useState<string>();

  if (usuario) return <Navigate to={rutaInicioPorRol(usuario.rol)} replace />;

  const set = (campo: keyof typeof form) => (e: React.ChangeEvent<HTMLInputElement>) => setForm((f) => ({ ...f, [campo]: e.target.value }));
  const errorApi = registro.error ? aApiError(registro.error) : null;

  const onSubmit = (e: FormEvent) => {
    e.preventDefault();
    if (!acepto) {
      setErrorConsentimiento('Para crear tu cuenta tenés que aceptar la Política de Privacidad (Ley 25.326).');
      return;
    }
    setErrorConsentimiento(undefined);
    registro.mutate(
      {
        nombreCompleto: form.nombreCompleto.trim(),
        email: form.email.trim(),
        telefono: form.telefono.trim(),
        ...(form.dni.trim() ? { dni: form.dni.trim() } : {}),
        password: form.password,
        aceptoLey25326: true,
      },
      {
        onSuccess: (auth) => {
          iniciarSesion(auth);
          const destino = typeof desde === 'string' && desde.startsWith('/') && !desde.startsWith('//') ? desde : '/';
          navigate(destino, { replace: true });
        },
      },
    );
  };

  return (
    <Card className="mx-auto max-w-xl">
      <h1 className="text-3xl font-bold tracking-tight md:text-4xl">Crear cuenta de cliente</h1>
      <p className="mt-2 text-md text-primary/75">Completá tus datos y aceptá la política de privacidad. Con una sola cuenta reservás en todos los negocios de Milo y solo pedimos lo necesario.</p>
      <form onSubmit={onSubmit} className="mt-6 space-y-5" noValidate>
        <Input etiqueta="Nombre completo" required autoComplete="name" value={form.nombreCompleto} onChange={set('nombreCompleto')} error={errorApi?.errorDe('nombreCompleto')} maxLength={150} />
        <Input etiqueta="Email" type="email" required autoComplete="email" value={form.email} onChange={set('email')} error={errorApi?.errorDe('email')} />
        <Input etiqueta="Teléfono" type="tel" required autoComplete="tel" value={form.telefono} onChange={set('telefono')} error={errorApi?.errorDe('telefono')} ayuda="Ej.: +54 11 5555-1234" />
        <Input etiqueta="DNI (opcional)" inputMode="numeric" value={form.dni} onChange={set('dni')} error={errorApi?.errorDe('dni')} ayuda="7 u 8 dígitos, sin puntos." maxLength={8} />
        <Input etiqueta="Contraseña" type="password" required autoComplete="new-password" value={form.password} onChange={set('password')} error={errorApi?.errorDe('password')} ayuda="Entre 8 y 72 caracteres." minLength={8} maxLength={72} />
        <ConsentimientoLey25326 checked={acepto} onChange={(v) => { setAcepto(v); if (v) setErrorConsentimiento(undefined); }} error={errorConsentimiento ?? errorApi?.errorDe('aceptoLey25326')} />
        <ErrorAlert error={registro.error} titulo="No pudimos crear tu cuenta" />
        <Button type="submit" variante="acento" tamanio="lg" className="w-full" cargando={registro.isPending} icono={<UserPlus className="size-5" aria-hidden />}>
          Crear cuenta
        </Button>
        <p className="text-md text-primary/75">
          ¿Ya tenés cuenta?{' '}
          <Link to="/login" state={location.state} className="font-semibold text-secondary-strong underline underline-offset-2">
            Ingresá
          </Link>
        </p>
        <ClausulaAaip />
      </form>
    </Card>
  );
}
