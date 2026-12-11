import { Briefcase, Crown, LogIn, Scissors, User } from 'lucide-react';
import { useState, type FormEvent, type ReactNode } from 'react';
import { Link, Navigate, useLocation, useNavigate } from 'react-router-dom';
import { useLogin } from '../../api/auth';
import type { AuthResponse, Rol } from '../../api/types';
import { sessionStore } from '../../auth/session';
import { rutaInicioPorRol, useAuth } from '../../auth/useAuth';
import { Alert } from '../../components/ui/Alert';
import { Button } from '../../components/ui/Button';
import { Card } from '../../components/ui/Card';
import { ErrorAlert } from '../../components/ui/Estados';
import { Input } from '../../components/ui/Field';
import { MOSTRAR_LOGIN_DEMO } from '../../lib/config';
import { CUENTAS_DEMO_EXTRA, CUENTAS_DEMO_PRINCIPALES, type CuentaDemo } from './cuentasDemo';

const ICONO_ROL: Record<Rol, ReactNode> = {
  OWNER: <Crown className="size-5" aria-hidden />,
  ADMIN: <Briefcase className="size-5" aria-hidden />,
  EMPLEADO: <Scissors className="size-5" aria-hidden />,
  CLIENTE: <User className="size-5" aria-hidden />,
};

const AVISO_CIERRE: Record<string, string> = {
  expirada: 'Tu sesión expiró. Volvé a iniciar sesión.',
  'no-autorizado': 'Tu sesión ya no es válida. Volvé a iniciar sesión.',
  'cuenta-suprimida': 'Tus datos fueron suprimidos y la sesión se cerró.',
};

/** Destino tras el login: la ruta protegida que se intentó abrir, si es interna. */
function destinoSeguro(desde: unknown, rol: Rol): string {
  if (typeof desde === 'string' && desde.startsWith('/') && !desde.startsWith('//') && desde !== '/login') {
    return desde;
  }
  return rutaInicioPorRol(rol);
}

export function LoginPage() {
  const { usuario, iniciarSesion } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const estado = location.state as { desde?: string; mensajeSupresion?: string } | null;
  const desde = estado?.desde;
  const login = useLogin();
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [cuentaEnCurso, setCuentaEnCurso] = useState<string | null>(null);
  const motivo = sessionStore.motivoUltimoCierre();

  if (usuario) {
    return <Navigate to={rutaInicioPorRol(usuario.rol)} replace />;
  }

  const ingresar = (credenciales: { email: string; password: string }) => {
    login.mutate(credenciales, {
      onSuccess: (auth: AuthResponse) => {
        iniciarSesion(auth);
        navigate(destinoSeguro(desde, auth.usuario.rol), { replace: true });
      },
      onSettled: () => setCuentaEnCurso(null),
    });
  };

  const onSubmit = (e: FormEvent) => {
    e.preventDefault();
    ingresar({ email, password });
  };

  const ingresarDemo = (c: CuentaDemo) => {
    setCuentaEnCurso(c.email);
    ingresar({ email: c.email, password: c.password });
  };

  return (
    <div className="mx-auto grid max-w-5xl gap-6 lg:grid-cols-2">
      <Card>
        <h1 className="text-2xl font-bold">Ingresar a Milo</h1>
        <p className="mt-1 text-sm text-primary/70">Un único acceso para clientes, equipos de los negocios y el owner de la plataforma.</p>
        {motivo && AVISO_CIERRE[motivo] && (
          <Alert tipo="advertencia" className="mt-4">
            {AVISO_CIERRE[motivo]}
            {estado?.mensajeSupresion && <p className="mt-1">{estado.mensajeSupresion}</p>}
          </Alert>
        )}
        <form onSubmit={onSubmit} className="mt-5 space-y-4" noValidate>
          <Input etiqueta="Email" type="email" autoComplete="username" required value={email} onChange={(e) => setEmail(e.target.value)} />
          <Input etiqueta="Contraseña" type="password" autoComplete="current-password" required value={password} onChange={(e) => setPassword(e.target.value)} />
          <ErrorAlert error={login.error} titulo="No pudimos iniciar sesión" />
          <Button type="submit" className="w-full" cargando={login.isPending && !cuentaEnCurso} disabled={!email || !password || login.isPending} icono={<LogIn className="size-4" aria-hidden />}>
            Ingresar
          </Button>
        </form>
        <p className="mt-4 text-sm text-primary/70">
          ¿No tenés cuenta?{' '}
          <Link to="/registro" state={location.state} className="font-medium text-secondary-strong underline">
            Registrate como cliente
          </Link>{' '}
          o{' '}
          <Link to="/registro-negocio" className="font-medium text-secondary-strong underline">
            registrá tu negocio
          </Link>
          .
        </p>
        <p className="mt-2 text-xs text-primary/70">Por seguridad, la sesión se guarda solo en memoria: si recargás la página tenés que volver a ingresar.</p>
      </Card>

      {MOSTRAR_LOGIN_DEMO && (
        <Card>
          <h2 className="text-lg font-semibold">Acceso rápido con cuentas demo</h2>
          <p className="mt-1 text-sm text-primary/70">Datos ficticios del entorno de desarrollo (docs/05). Un clic y entrás con ese rol.</p>
          <div className="mt-4 grid gap-3 sm:grid-cols-2">
            {CUENTAS_DEMO_PRINCIPALES.map((c) => (
              <button
                key={c.email}
                type="button"
                onClick={() => ingresarDemo(c)}
                disabled={login.isPending}
                className="flex items-start gap-3 rounded-lg border border-primary/15 p-3 text-left hover:border-accent hover:bg-accent/5 disabled:opacity-60"
              >
                <span className="rounded-md bg-primary p-2 text-accent">{ICONO_ROL[c.rol]}</span>
                <span className="min-w-0">
                  <span className="block text-sm font-semibold">{cuentaEnCurso === c.email ? 'Ingresando…' : `Entrar como ${c.rol === 'EMPLEADO' ? 'Empleado' : c.rol.charAt(0) + c.rol.slice(1).toLowerCase()}`}</span>
                  <span className="block truncate text-xs text-primary/70">{c.nombre}</span>
                  <span className="block truncate text-xs text-primary/70">{c.detalle}</span>
                </span>
              </button>
            ))}
          </div>
          <details className="mt-4">
            <summary className="cursor-pointer text-sm font-medium text-secondary-strong">Otras cuentas demo</summary>
            <ul className="mt-2 divide-y divide-primary/10">
              {CUENTAS_DEMO_EXTRA.map((c) => (
                <li key={c.email} className="flex items-center justify-between gap-2 py-2">
                  <span className="min-w-0 text-sm">
                    <span className="font-medium">{c.nombre}</span>
                    <span className="block truncate text-xs text-primary/70">{c.detalle}</span>
                  </span>
                  <Button variante="secundario" tamanio="sm" onClick={() => ingresarDemo(c)} disabled={login.isPending} cargando={cuentaEnCurso === c.email}>
                    Entrar
                  </Button>
                </li>
              ))}
            </ul>
          </details>
        </Card>
      )}
    </div>
  );
}
