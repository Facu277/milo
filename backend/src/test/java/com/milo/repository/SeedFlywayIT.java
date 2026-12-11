package com.milo.repository;

import static com.milo.support.SeedIds.*;
import static org.assertj.core.api.Assertions.assertThat;

import com.milo.support.IntegracionTestBase;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

/**
 * Perfil test: las migraciones de esquema (db/migration: V1, V3, V4) más el seed demo
 * (db/seed-dev: V2, V3.1) se aplican sobre PostgreSQL 19 y el seed es coherente con docs/05.
 * Solo lectura. La contraparte sin seed (producción) es {@link MigracionesSinSeedIT}.
 */
@Transactional
@DisplayName("Flyway esquema + seed-dev (docs/05) sobre PostgreSQL 19 real")
class SeedFlywayIT extends IntegracionTestBase {

    @Test
    void flywayAplicoEsquemaYSeedEnOrdenSinErrores() {
        List<Map<String, Object>> historial = jdbc.queryForList(
                "select version, success from flyway_schema_history where version is not null order by installed_rank");

        assertThat(historial).extracting(f -> f.get("version")).containsExactly("1", "2", "3", "3.1", "4");
        assertThat(historial).allSatisfy(f -> assertThat(f.get("success")).isEqualTo(true));
    }

    @Test
    void conteosDelSeedCoincidenConDoc05() {
        assertThat(contar("owners")).isEqualTo(1);
        assertThat(contar("negocios")).isEqualTo(3);
        assertThat(contar("usuarios_negocio")).isEqualTo(6);
        assertThat(contar("clientes")).isEqualTo(3);
        assertThat(contar("servicios")).isEqualTo(5);
        assertThat(contar("empleado_servicio")).isEqualTo(7);
        // Sofía lun-sáb (6) + Camila lun-sáb (6) + Lucas y Diego mar-sáb x 2 servicios (20).
        assertThat(contar("agendas_empleado")).isEqualTo(32);
        assertThat(contar("turnos")).isEqualTo(5);
        assertThat(contar("cliente_negocio")).isEqualTo(5);
        assertThat(contar("notificaciones_simuladas")).isZero();
    }

    @Test
    void rolesDeUsuariosDeNegocio() {
        assertThat(jdbc.queryForObject("select count(*) from usuarios_negocio where rol = 'ADMIN'", Long.class))
                .isEqualTo(3);
        assertThat(jdbc.queryForObject("select count(*) from usuarios_negocio where rol = 'EMPLEADO'", Long.class))
                .isEqualTo(3);
        assertThat(jdbc.queryForObject("select count(*) from usuarios_negocio where activo = false", Long.class))
                .isZero();
    }

    @Test
    void negociosConEstadoCbuDuracionYConsentimientoDelDoc05() {
        Map<String, Object> belgrano = jdbc.queryForMap("select * from negocios where id = ?", NEGOCIO_BELGRANO);
        assertThat(belgrano.get("nombre")).isEqualTo("Estudio Estético Belgrano");
        assertThat(belgrano.get("estado")).isEqualTo("HABILITADO");
        assertThat(belgrano.get("duracion_definida_por_admin")).isEqualTo(true);
        assertThat(belgrano.get("cantidad_empleados")).isEqualTo(3);
        assertThat(belgrano.get("cbu_alias")).isEqualTo("ESTETICA.BELGRANO.MP");
        assertThat(belgrano.get("cbu")).isEqualTo("0000003100045892104412");

        Map<String, Object> barberia = jdbc.queryForMap("select * from negocios where id = ?", NEGOCIO_BARBERIA);
        assertThat(barberia.get("estado")).isEqualTo("HABILITADO");
        assertThat(barberia.get("duracion_definida_por_admin")).isEqualTo(false);
        assertThat(barberia.get("cantidad_empleados")).isEqualTo(2);
        assertThat(barberia.get("cbu_alias")).isEqualTo("BARBERIA.NORTE.ARS");
        assertThat(barberia.get("cbu")).isEqualTo("0000003100099123450088");

        Map<String, Object> kinesio = jdbc.queryForMap("select * from negocios where id = ?", NEGOCIO_KINESIO);
        assertThat(kinesio.get("estado")).isEqualTo("DESHABILITADO");
        assertThat(kinesio.get("motivo_suspension")).isEqualTo("Documentación comercial pendiente de verificación.");
        assertThat(kinesio.get("cbu")).isNull();

        // V3: backfill del consentimiento Ley 25.326 art. 5 sobre los negocios del seed V2.
        assertThat(jdbc.queryForObject(
                "select count(*) from negocios where acepto_ley_25326 = true and fecha_consentimiento is not null",
                Long.class)).isEqualTo(3);
    }

    @Test
    void serviciosConMontosArsYDuracionDual() {
        List<Map<String, Object>> servicios = jdbc.queryForList(
                "select id, monto_ars, duracion_minutos from servicios order by id");

        assertThat(servicios).extracting(s -> ((BigDecimal) s.get("monto_ars")).stripTrailingZeros().toPlainString())
                .containsExactly("28500", "18000", "22000", "16500", "12000");
        // Negocio 1 (duración fija por Admin): 60/45/50. Negocio 2 (flexible): NULL.
        assertThat(servicios).extracting(s -> s.get("duracion_minutos"))
                .containsExactly(60, 45, 50, null, null);
    }

    @Test
    void clientesConConsentimientoYDniOpcional() {
        assertThat(jdbc.queryForObject(
                "select count(*) from clientes where acepto_ley_25326 = true and anonimizado = false", Long.class))
                .isEqualTo(3);
        assertThat(jdbc.queryForObject("select dni from clientes where id = ?", String.class, FLOR_CLIENTE)).isNull();
        assertThat(jdbc.queryForObject("select dni from clientes where id = ?", String.class, JUAN_CLIENTE))
                .isEqualTo("30111222");
    }

    @Test
    void cadaHabilitacionEmpleadoServicioTieneAlMenosUnaAgenda() {
        Long sinAgenda = jdbc.queryForObject("""
                select count(*) from empleado_servicio es
                where not exists (
                    select 1 from agendas_empleado a
                    where a.empleado_id = es.empleado_id and a.negocio_id = es.negocio_id
                      and (a.servicio_id is null or a.servicio_id = es.servicio_id))
                """, Long.class);
        assertThat(sinAgenda).isZero();
    }

    @Test
    void agendasDeLaBarberiaTienenDuracionPersonalizadaEnLosRangosDelDoc05() {
        // Corte Clásico 45-60 min, Fade 30-45 min.
        assertThat(jdbc.queryForList("select distinct duracion_personalizada_minutos from agendas_empleado "
                + "where servicio_id = ?", Integer.class, SRV_CORTE_CLASICO)).containsExactlyInAnyOrder(50, 55);
        assertThat(jdbc.queryForList("select distinct duracion_personalizada_minutos from agendas_empleado "
                + "where servicio_id = ?", Integer.class, SRV_FADE)).containsExactly(40);
    }

    @Test
    void turnosTrn101a105ConEstadosMontosYFechasRelativasDelDoc05() {
        Map<String, Map<String, Object>> turnos = new java.util.HashMap<>();
        jdbc.queryForList("select * from turnos").forEach(t -> turnos.put((String) t.get("codigo_reserva"), t));

        assertThat(turnos).containsOnlyKeys("TRN-101", "TRN-102", "TRN-103", "TRN-104", "TRN-105");
        assertThat(turnos.get("TRN-101").get("estado")).isEqualTo("CONFIRMADO");
        assertThat(turnos.get("TRN-102").get("estado")).isEqualTo("EN_CURSO");
        assertThat(turnos.get("TRN-103").get("estado")).isEqualTo("FINALIZADO");
        assertThat(turnos.get("TRN-104").get("estado")).isEqualTo("CONFIRMADO");
        assertThat(turnos.get("TRN-105").get("estado")).isEqualTo("CANCELADO");
        assertThat(turnos.get("TRN-105").get("cancelado_por")).isEqualTo("CLIENTE");
        assertThat(turnos.get("TRN-105").get("reembolsado")).isEqualTo(false);
        assertThat(turnos.get("TRN-102").get("metodo_pago")).isEqualTo("TRANSFERENCIA");
        assertThat(turnos.get("TRN-102").get("comprobante_url")).isNotNull();

        // Fechas relativas a la migración: TRN-102 es "hoy" (del momento en que corrió Flyway).
        LocalDate dia = ((java.sql.Date) turnos.get("TRN-102").get("fecha")).toLocalDate();
        assertThat(dia).isBetween(hoy().minusDays(1), hoy());
        assertThat(fecha(turnos, "TRN-101")).isEqualTo(dia.plusDays(1));
        assertThat(fecha(turnos, "TRN-103")).isEqualTo(dia.minusDays(1));
        assertThat(fecha(turnos, "TRN-104")).isEqualTo(dia.plusDays(3));
        assertThat(fecha(turnos, "TRN-105")).isEqualTo(dia.minusDays(3));

        // El lugar es la copia de la dirección del local.
        assertThat(jdbc.queryForObject("select count(*) from turnos t join negocios n on n.id = t.negocio_id "
                + "where t.lugar <> n.direccion_local", Long.class)).isZero();
        // Monto del turno = monto del servicio.
        assertThat(jdbc.queryForObject("select count(*) from turnos t join servicios s on s.id = t.servicio_id "
                + "where t.monto_ars <> s.monto_ars", Long.class)).isZero();
    }

    @Test
    void carteraClienteNegocioUnVinculoPorParConTurnoConfirmado() {
        List<Map<String, Object>> vinculos = jdbc.queryForList(
                "select cliente_id, negocio_id from cliente_negocio order by cliente_id, negocio_id");
        assertThat(vinculos).extracting(v -> v.get("cliente_id") + "/" + v.get("negocio_id")).containsExactly(
                JUAN_CLIENTE + "/" + NEGOCIO_BELGRANO, JUAN_CLIENTE + "/" + NEGOCIO_BARBERIA,
                FLOR_CLIENTE + "/" + NEGOCIO_BELGRANO,
                TOMAS_CLIENTE + "/" + NEGOCIO_BELGRANO, TOMAS_CLIENTE + "/" + NEGOCIO_BARBERIA);
    }

    private long contar(String tabla) {
        return jdbc.queryForObject("select count(*) from " + tabla, Long.class);
    }

    private static LocalDate fecha(Map<String, Map<String, Object>> turnos, String codigo) {
        return ((java.sql.Date) turnos.get(codigo).get("fecha")).toLocalDate();
    }
}
