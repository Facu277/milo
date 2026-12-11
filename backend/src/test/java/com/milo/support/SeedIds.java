package com.milo.support;

import java.util.UUID;

/** Identificadores deterministas del seed db/seed-dev V2/V3_1 (docs/05). */
public final class SeedIds {

    public static final UUID OWNER = UUID.fromString("00000000-0000-0000-0000-000000000001");

    public static final UUID NEGOCIO_BELGRANO = UUID.fromString("10000000-0000-0000-0000-000000000001");
    public static final UUID NEGOCIO_BARBERIA = UUID.fromString("10000000-0000-0000-0000-000000000002");
    public static final UUID NEGOCIO_KINESIO = UUID.fromString("10000000-0000-0000-0000-000000000003");

    public static final UUID LUCIA_ADMIN = UUID.fromString("20000000-0000-0000-0000-000000000001");
    public static final UUID SOFIA_EMPLEADO = UUID.fromString("20000000-0000-0000-0000-000000000002");
    public static final UUID CAMILA_EMPLEADO = UUID.fromString("20000000-0000-0000-0000-000000000003");
    public static final UUID DIEGO_ADMIN = UUID.fromString("20000000-0000-0000-0000-000000000004");
    public static final UUID LUCAS_EMPLEADO = UUID.fromString("20000000-0000-0000-0000-000000000005");
    public static final UUID VALERIA_ADMIN = UUID.fromString("20000000-0000-0000-0000-000000000006");

    public static final UUID JUAN_CLIENTE = UUID.fromString("30000000-0000-0000-0000-000000000001");
    public static final UUID FLOR_CLIENTE = UUID.fromString("30000000-0000-0000-0000-000000000002");
    public static final UUID TOMAS_CLIENTE = UUID.fromString("30000000-0000-0000-0000-000000000003");

    public static final UUID SRV_LIMPIEZA_FACIAL = UUID.fromString("40000000-0000-0000-0000-000000000001");
    public static final UUID SRV_MANICURIA = UUID.fromString("40000000-0000-0000-0000-000000000002");
    public static final UUID SRV_LIFTING = UUID.fromString("40000000-0000-0000-0000-000000000003");
    public static final UUID SRV_CORTE_CLASICO = UUID.fromString("40000000-0000-0000-0000-000000000004");
    public static final UUID SRV_FADE = UUID.fromString("40000000-0000-0000-0000-000000000005");

    public static final UUID TRN_101 = UUID.fromString("60000000-0000-0000-0000-000000000101");
    public static final UUID TRN_102 = UUID.fromString("60000000-0000-0000-0000-000000000102");
    public static final UUID TRN_103 = UUID.fromString("60000000-0000-0000-0000-000000000103");
    public static final UUID TRN_104 = UUID.fromString("60000000-0000-0000-0000-000000000104");
    public static final UUID TRN_105 = UUID.fromString("60000000-0000-0000-0000-000000000105");

    public static final String EMAIL_OWNER = "owner@milo.app";
    public static final String EMAIL_LUCIA = "lucia@esteticabelgrano.com.ar";
    public static final String EMAIL_SOFIA = "sofia@esteticabelgrano.com.ar";
    public static final String EMAIL_DIEGO = "diego@barberianorte.com.ar";
    public static final String EMAIL_VALERIA = "valeria@kinesiocentro.com.ar";
    public static final String EMAIL_JUAN = "juan.perez@gmail.com";
    public static final String EMAIL_FLOR = "flor.diaz@hotmail.com";
    public static final String EMAIL_TOMAS = "tomas.g@yahoo.com.ar";

    public static final String PASSWORD_OWNER = "MiloOwner2026!";
    public static final String PASSWORD_ADMIN = "Admin123!";
    public static final String PASSWORD_EMPLEADO = "Empleado123!";
    public static final String PASSWORD_CLIENTE = "Cliente123!";

    private SeedIds() {
    }
}
