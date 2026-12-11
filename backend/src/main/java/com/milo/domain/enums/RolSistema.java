package com.milo.domain.enums;

/**
 * Roles del sistema. En BD: owners.rol solo admite OWNER (CHECK) y usuarios_negocio.rol solo ADMIN/EMPLEADO (CHECK). CLIENTE se usa en seguridad (JWT), no se persiste como columna.
 */
public enum RolSistema {
    OWNER,
    ADMIN,
    EMPLEADO,
    CLIENTE
}
