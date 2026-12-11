import {
  Building2,
  CalendarCheck,
  CalendarClock,
  CalendarPlus,
  CalendarRange,
  ClipboardList,
  Clock,
  Contact,
  LayoutDashboard,
  LogIn,
  Mail,
  ShieldCheck,
  Store,
  UserPlus,
  Users,
  type LucideIcon,
} from 'lucide-react';
import type { Rol } from '../../api/types';

export interface ItemNav {
  a: string;
  texto: string;
  /** Texto corto para la barra inferior del móvil (hasta 5 destinos en 375 px). */
  corto?: string;
  icono: LucideIcon;
  fin?: boolean;
}

export type ClaveNav = Rol | 'PUBLICO';

/** Destinos de cada rol, en orden de uso. Los primeros 5 van a la barra inferior del móvil. */
export const NAV: Record<ClaveNav, ItemNav[]> = {
  PUBLICO: [
    { a: '/', texto: 'Reservar turno', corto: 'Reservar', icono: CalendarPlus, fin: true },
    { a: '/login', texto: 'Ingresar', icono: LogIn },
    { a: '/registro', texto: 'Crear cuenta', corto: 'Registrate', icono: UserPlus },
    { a: '/registro-negocio', texto: 'Registrá tu negocio', corto: 'Tu negocio', icono: Store },
  ],
  CLIENTE: [
    { a: '/', texto: 'Reservar turno', corto: 'Reservar', icono: CalendarPlus, fin: true },
    { a: '/mis-turnos', texto: 'Mis turnos', icono: CalendarCheck },
    { a: '/bandeja', texto: 'Emails', icono: Mail },
    { a: '/privacidad', texto: 'Mis datos', icono: ShieldCheck },
  ],
  ADMIN: [
    { a: '/admin', texto: 'Métricas', icono: LayoutDashboard, fin: true },
    { a: '/admin/turnos', texto: 'Turnos', icono: CalendarCheck },
    { a: '/admin/servicios', texto: 'Servicios', icono: ClipboardList },
    { a: '/admin/empleados', texto: 'Equipo', icono: Users },
    { a: '/admin/agendas', texto: 'Agendas', icono: CalendarRange },
    { a: '/admin/clientes', texto: 'Clientes', icono: Contact },
    { a: '/admin/negocio', texto: 'Negocio', icono: Store },
    { a: '/bandeja', texto: 'Emails', icono: Mail },
    { a: '/empleado', texto: 'Mi agenda', icono: CalendarClock },
  ],
  EMPLEADO: [
    { a: '/empleado', texto: 'Mis turnos', icono: CalendarCheck, fin: true },
    { a: '/empleado/disponibilidad', texto: 'Mi disponibilidad', corto: 'Disponibilidad', icono: Clock },
  ],
  OWNER: [
    { a: '/owner', texto: 'Métricas globales', corto: 'Métricas', icono: LayoutDashboard, fin: true },
    { a: '/owner/negocios', texto: 'Negocios', icono: Building2 },
    { a: '/bandeja', texto: 'Auditoría de emails', corto: 'Emails', icono: Mail },
  ],
};

/** Paneles con barra lateral en ≥ lg (MASTER §5): admin y owner. */
export const CON_SIDEBAR: ReadonlySet<ClaveNav> = new Set<ClaveNav>(['ADMIN', 'OWNER']);

export const MAX_NAV_INFERIOR = 5;

export const ETIQUETA_ROL: Record<Rol, string> = {
  OWNER: 'Owner',
  ADMIN: 'Admin',
  EMPLEADO: 'Empleado',
  CLIENTE: 'Cliente',
};
