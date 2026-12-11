import { lazy, Suspense } from 'react';
import { Link, Route, Routes } from 'react-router-dom';
import { AppLayout } from '../components/layout/AppLayout';
import { clasesBoton } from '../components/ui/clases';
import { MapPinOff } from 'lucide-react';
import { Card } from '../components/ui/Card';
import { IlustracionMarca } from '../components/ui/Ilustracion';
import { LoginPage } from '../features/auth/LoginPage';
import { PoliticaPrivacidadPage } from '../features/auth/PoliticaPrivacidadPage';
import { RegistroClientePage } from '../features/auth/RegistroClientePage';
import { RegistroNegocioPage } from '../features/auth/RegistroNegocioPage';
import { CheckoutPage } from '../features/checkout/CheckoutPage';
import { MisTurnosPage } from '../features/cliente/MisTurnosPage';
import { ReprogramarPage } from '../features/cliente/ReprogramarPage';
import { TurnoDetallePage } from '../features/cliente/TurnoDetallePage';
import { NegociosPage } from '../features/publico/NegociosPage';
import { ReservarPage } from '../features/publico/ReservarPage';
import { RequiereRol } from './RequiereRol';
import { Cargando } from '../components/ui/Estados';

// Paneles por rol en chunks separados: un cliente no descarga el código del admin ni del owner.
const AdminAgendasPage = lazy(() => import('../features/admin/AdminAgendasPage').then((m) => ({ default: m.AdminAgendasPage })));
const AdminClientesPage = lazy(() => import('../features/admin/AdminClientesPage').then((m) => ({ default: m.AdminClientesPage })));
const AdminDashboard = lazy(() => import('../features/admin/AdminDashboard').then((m) => ({ default: m.AdminDashboard })));
const AdminEmpleadosPage = lazy(() => import('../features/admin/AdminEmpleadosPage').then((m) => ({ default: m.AdminEmpleadosPage })));
const AdminNegocioPage = lazy(() => import('../features/admin/AdminNegocioPage').then((m) => ({ default: m.AdminNegocioPage })));
const AdminServiciosPage = lazy(() => import('../features/admin/AdminServiciosPage').then((m) => ({ default: m.AdminServiciosPage })));
const AdminTurnosPage = lazy(() => import('../features/admin/AdminTurnosPage').then((m) => ({ default: m.AdminTurnosPage })));
const EmpleadoAgendaPage = lazy(() => import('../features/empleado/EmpleadoAgendaPage').then((m) => ({ default: m.EmpleadoAgendaPage })));
const EmpleadoDisponibilidadPage = lazy(() => import('../features/empleado/EmpleadoDisponibilidadPage').then((m) => ({ default: m.EmpleadoDisponibilidadPage })));
const BandejaPage = lazy(() => import('../features/notificaciones/BandejaPage').then((m) => ({ default: m.BandejaPage })));
const OwnerDashboard = lazy(() => import('../features/owner/OwnerDashboard').then((m) => ({ default: m.OwnerDashboard })));
const OwnerNegocioDetallePage = lazy(() => import('../features/owner/OwnerNegocioDetallePage').then((m) => ({ default: m.OwnerNegocioDetallePage })));
const OwnerNegociosPage = lazy(() => import('../features/owner/OwnerNegociosPage').then((m) => ({ default: m.OwnerNegociosPage })));
const PrivacidadPage = lazy(() => import('../features/privacidad/PrivacidadPage').then((m) => ({ default: m.PrivacidadPage })));

/**
 * Mapa de rutas. Las de /mis-turnos/:id/... coinciden con las rutas que el backend pone en
 * los botones de los emails simulados (AccionNotificacion.ruta).
 */
export function AppRoutes() {
  return (
    <Suspense fallback={<Cargando />}>
    <Routes>
      <Route element={<AppLayout />}>
        {/* Público */}
        <Route index element={<NegociosPage />} />
        <Route path="negocios/:negocioId" element={<ReservarPage />} />
        <Route path="login" element={<LoginPage />} />
        <Route path="registro" element={<RegistroClientePage />} />
        <Route path="registro-negocio" element={<RegistroNegocioPage />} />
        <Route path="politica-de-privacidad" element={<PoliticaPrivacidadPage />} />

        {/* CLIENTE */}
        <Route element={<RequiereRol roles={['CLIENTE']} />}>
          <Route path="checkout/:turnoId" element={<CheckoutPage />} />
          <Route path="mis-turnos" element={<MisTurnosPage />} />
          <Route path="mis-turnos/:turnoId" element={<TurnoDetallePage />} />
          <Route path="mis-turnos/:turnoId/reprogramar" element={<ReprogramarPage />} />
          <Route path="mis-turnos/:turnoId/cancelar" element={<TurnoDetallePage accion="cancelar" />} />
          <Route path="mis-turnos/:turnoId/cancelar-con-reembolso" element={<TurnoDetallePage accion="reembolso" />} />
          <Route path="privacidad" element={<PrivacidadPage />} />
        </Route>

        {/* Bandeja: CLIENTE (propia), ADMIN (su negocio), OWNER (auditoría) */}
        <Route element={<RequiereRol roles={['CLIENTE', 'ADMIN', 'OWNER']} />}>
          <Route path="bandeja" element={<BandejaPage />} />
        </Route>

        {/* ADMIN */}
        <Route element={<RequiereRol roles={['ADMIN']} />}>
          <Route path="admin" element={<AdminDashboard />} />
          <Route path="admin/turnos" element={<AdminTurnosPage />} />
          <Route path="admin/servicios" element={<AdminServiciosPage />} />
          <Route path="admin/empleados" element={<AdminEmpleadosPage />} />
          <Route path="admin/agendas" element={<AdminAgendasPage />} />
          <Route path="admin/clientes" element={<AdminClientesPage />} />
          <Route path="admin/negocio" element={<AdminNegocioPage />} />
        </Route>

        {/* EMPLEADO (y ADMIN que también presta servicios) */}
        <Route element={<RequiereRol roles={['EMPLEADO', 'ADMIN']} />}>
          <Route path="empleado" element={<EmpleadoAgendaPage />} />
          <Route path="empleado/disponibilidad" element={<EmpleadoDisponibilidadPage />} />
        </Route>

        {/* OWNER */}
        <Route element={<RequiereRol roles={['OWNER']} />}>
          <Route path="owner" element={<OwnerDashboard />} />
          <Route path="owner/negocios" element={<OwnerNegociosPage />} />
          <Route path="owner/negocios/:negocioId" element={<OwnerNegocioDetallePage />} />
        </Route>

        <Route path="*" element={<NoEncontrada />} />
      </Route>
    </Routes>
    </Suspense>
  );
}

function NoEncontrada() {
  return (
    <Card className="mx-auto flex max-w-lg flex-col items-center text-center">
      <IlustracionMarca icono={MapPinOff} />
      <h1 className="mt-4 text-3xl font-bold tracking-tight">Página no encontrada</h1>
      <p className="mt-2 text-md text-primary/75">La dirección no existe o cambió. Volvé al inicio para seguir.</p>
      <Link to="/" className={`${clasesBoton('acento')} mt-6`}>
        Ir al inicio
      </Link>
    </Card>
  );
}
