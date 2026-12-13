import { useState, type FormEvent } from 'react';
import { Link, Navigate, useLocation, useNavigate } from 'react-router-dom';
import { useLogin } from '../../api/auth';
import type { AuthResponse, Rol } from '../../api/types';
import { sessionStore } from '../../auth/session';
import { rutaInicioPorRol, useAuth } from '../../auth/useAuth';
import { Alert } from '../../components/ui/Alert';
import { Button } from '../../components/ui/Button';
import { Card, PageHeader } from '../../components/ui/Card';
import { ErrorAlert } from '../../components/ui/Estados';
import { Input } from '../../components/ui/Field';
import { MOSTRAR_LOGIN_DEMO } from '../../lib/config';
import { CUENTAS_DEMO_EXTRA, CUENTAS_DEMO_PRINCIPALES, type CuentaDemo } from './cuentasDemo';

/** Qué puede hacer cada rol, para elegir la cuenta demo sin leer la documentación. */
const QUE_HACE: Record<Rol, string> = {
  OWNER: 'Supervisá todos los negocios y sus métricas.',
  ADMIN: 'Gestioná servicios, equipo, agendas y turnos.',
  EMPLEADO: 'Atendé tu agenda del día y marcá cada turno.',
  CLIENTE: 'Reservá, pagá y reprogramá tus turnos.',
};

const NOMBRE_ROL: Record<Rol, string> = { OWNER: 'Owner', ADMIN: 'Admin', EMPLEADO: 'Empleado', CLIENTE: 'Cliente' };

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
    <div className="mx-auto max-w-6xl">
      <PageHeader
        titulo="Ingresá a Milo"
        descripcion={
          MOSTRAR_LOGIN_DEMO
            ? 'Probá Milo en un clic con una cuenta demo, o ingresá con tu email y contraseña.'
            : 'Un único acceso para clientes, equipos de los negocios y el owner de la plataforma.'
        }
      />
      {motivo && AVISO_CIERRE[motivo] && (
        <Alert tipo="advertencia" className="mb-6">
          {AVISO_CIERRE[motivo]}
          {estado?.mensajeSupresion && <p className="mt-1">{estado.mensajeSupresion}</p>}
        </Alert>
      )}
      <div className={`grid gap-6 ${MOSTRAR_LOGIN_DEMO ? 'lg:grid-cols-[minmax(0,1.1fr)_minmax(0,1fr)] lg:items-start' : 'mx-auto max-w-xl'}`}>
        {MOSTRAR_LOGIN_DEMO && (
          <section aria-labelledby="titulo-demo" className="rounded-card border border-borde bg-white p-5 sm:p-6">
            <h2 id="titulo-demo" className="text-2xl font-bold">
              Probá Milo con una cuenta demo
            </h2>
            <p className="mt-1 text-md text-primary/75">Elegí un rol y entrás con datos ficticios.</p>
            <ul className="mt-5 divide-y divide-borde border-y border-borde">
              {CUENTAS_DEMO_PRINCIPALES.map((c) => (
                <li key={c.email}>
                  <button
                    type="button"
                    onClick={() => ingresarDemo(c)}
                    disabled={login.isPending}
                    className="group grid w-full grid-cols-[6.5rem_minmax(0,1fr)] items-baseline gap-x-4 gap-y-0.5 px-1 py-4 text-left transition-colors hover:bg-base disabled:opacity-60 sm:grid-cols-[8rem_minmax(0,1fr)_auto]"
                  >
                    <span className="font-display text-xl font-bold group-hover:text-accent-strong">{NOMBRE_ROL[c.rol]}</span>
                    <span className="min-w-0">
                      <span className="block text-md font-semibold">{c.nombre}</span>
                      <span className="block text-sm text-primary/75">{QUE_HACE[c.rol]}</span>
                    </span>
                    <span className="col-start-2 text-sm font-semibold text-secondary-strong sm:col-start-3">
                      {cuentaEnCurso === c.email ? 'Ingresando…' : `Entrar como ${NOMBRE_ROL[c.rol]}`}
                    </span>
                  </button>
                </li>
              ))}
            </ul>
            <details className="mt-5 rounded-control border border-borde">
              <summary className="flex min-h-12 cursor-pointer items-center px-4 text-md font-semibold text-secondary-strong">Ver otras cuentas demo</summary>
              <ul className="divide-y divide-primary/10 border-t border-borde px-4">
                {CUENTAS_DEMO_EXTRA.map((c) => (
                  <li key={c.email} className="flex items-center justify-between gap-3 py-3">
                    <span className="min-w-0">
                      <span className="block text-md font-semibold">{c.nombre}</span>
                      <span className="block text-sm text-primary/75">{c.detalle}</span>
                    </span>
                    <Button variante="secundario" tamanio="sm" onClick={() => ingresarDemo(c)} disabled={login.isPending} cargando={cuentaEnCurso === c.email}>
                      Entrar
                    </Button>
                  </li>
                ))}
              </ul>
            </details>
          </section>
        )}

        <Card>
          <h2 className="text-2xl font-bold">Ingresar con tu cuenta</h2>
          <p className="mt-1 text-md text-primary/75">Usá el email y la contraseña con los que te registraste.</p>
          <form onSubmit={onSubmit} className="mt-5 space-y-5" noValidate>
            <Input etiqueta="Email" type="email" autoComplete="username" required value={email} onChange={(e) => setEmail(e.target.value)} />
            <Input etiqueta="Contraseña" type="password" autoComplete="current-password" required value={password} onChange={(e) => setPassword(e.target.value)} />
            <ErrorAlert error={login.error} titulo="No pudimos iniciar sesión" />
            <Button type="submit" variante="primario" tamanio="lg" className="w-full" cargando={login.isPending && !cuentaEnCurso} disabled={!email || !password || login.isPending}>
              Ingresar
            </Button>
          </form>
          <p className="mt-5 text-md text-primary/75">
            ¿No tenés cuenta?{' '}
            <Link to="/registro" state={location.state} className="font-semibold text-secondary-strong underline underline-offset-2">
              Registrate como cliente
            </Link>{' '}
            o{' '}
            <Link to="/registro-negocio" className="font-semibold text-secondary-strong underline underline-offset-2">
              registrá tu negocio
            </Link>
            .
          </p>
          <p className="mt-3 text-sm text-primary/75">Por seguridad, la sesión se guarda solo en memoria: si recargás la página tenés que volver a ingresar.</p>
        </Card>
      </div>
    </div>
  );
}
