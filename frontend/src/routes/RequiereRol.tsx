import type { ReactNode } from 'react';
import { Link, Navigate, Outlet, useLocation } from 'react-router-dom';
import type { Rol } from '../api/types';
import { rutaInicioPorRol, useAuth } from '../auth/useAuth';
import { clasesBoton } from '../components/ui/clases';
import { Card } from '../components/ui/Card';

/** Ruta protegida por rol: sin sesión va al login (y vuelve después); con otro rol, aviso. */
export function RequiereRol({ roles, children }: { roles: Rol[]; children?: ReactNode }) {
  const { usuario } = useAuth();
  const location = useLocation();
  if (!usuario) {
    return <Navigate to="/login" replace state={{ desde: `${location.pathname}${location.search}` }} />;
  }
  if (!roles.includes(usuario.rol)) {
    return <SinPermiso inicio={rutaInicioPorRol(usuario.rol)} />;
  }
  return children ? <>{children}</> : <Outlet />;
}

function SinPermiso({ inicio }: { inicio: string }) {
  return (
    <Card className="mx-auto flex max-w-lg flex-col items-start border-l-4 border-l-danger">
      <h1 className="text-3xl font-bold">No tenés permisos para ver esta sección</h1>
      <p className="mt-2 text-md text-primary/75">Tu rol no tiene acceso a esta pantalla. Volvé a tu panel para seguir.</p>
      <Link to={inicio} className={`${clasesBoton('acento')} mt-6`}>
        Ir a mi panel
      </Link>
    </Card>
  );
}
