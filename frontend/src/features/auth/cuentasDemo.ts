import type { Rol } from '../../api/types';

/**
 * Cuentas ficticias del seed de desarrollo (docs/05 §1). Solo existen en el perfil dev/test
 * del backend; en producción no hay seed y estos botones se ocultan con
 * VITE_MOSTRAR_LOGIN_DEMO=false. No son secretos: están publicadas en la documentación.
 */
export interface CuentaDemo {
  rol: Rol;
  nombre: string;
  detalle: string;
  email: string;
  password: string;
}

export const CUENTAS_DEMO_PRINCIPALES: CuentaDemo[] = [
  { rol: 'OWNER', nombre: 'Martín Valenzuela', detalle: 'Owner de la plataforma', email: 'owner@milo.app', password: 'MiloOwner2026!' },
  { rol: 'ADMIN', nombre: 'Lucía Fernández', detalle: 'Admin en Estudio Estético Belgrano', email: 'lucia@esteticabelgrano.com.ar', password: 'Admin123!' },
  { rol: 'EMPLEADO', nombre: 'Sofía Méndez', detalle: 'Empleada en Estudio Estético Belgrano', email: 'sofia@esteticabelgrano.com.ar', password: 'Empleado123!' },
  { rol: 'CLIENTE', nombre: 'Juan Ignacio Pérez', detalle: 'Cliente multi-negocio', email: 'juan.perez@gmail.com', password: 'Cliente123!' },
];

export const CUENTAS_DEMO_EXTRA: CuentaDemo[] = [
  { rol: 'EMPLEADO', nombre: 'Camila Rojas', detalle: 'Empleada en Estudio Estético Belgrano', email: 'camila@esteticabelgrano.com.ar', password: 'Empleado123!' },
  { rol: 'ADMIN', nombre: 'Diego Pereyra', detalle: 'Admin y prestador en Barbería & Club Norte', email: 'diego@barberianorte.com.ar', password: 'Admin123!' },
  { rol: 'EMPLEADO', nombre: 'Lucas Sosa', detalle: 'Empleado en Barbería & Club Norte', email: 'lucas@barberianorte.com.ar', password: 'Empleado123!' },
  { rol: 'ADMIN', nombre: 'Valeria Gómez', detalle: 'Admin en Centro Kinésico (deshabilitado)', email: 'valeria@kinesiocentro.com.ar', password: 'Admin123!' },
  { rol: 'CLIENTE', nombre: 'María Florencia Díaz', detalle: 'Cliente', email: 'flor.diaz@hotmail.com', password: 'Cliente123!' },
  { rol: 'CLIENTE', nombre: 'Tomás Gutiérrez', detalle: 'Cliente', email: 'tomas.g@yahoo.com.ar', password: 'Cliente123!' },
];
