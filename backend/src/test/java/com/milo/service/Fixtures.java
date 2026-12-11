package com.milo.service;

import com.milo.config.security.UsuarioAutenticado;
import com.milo.domain.entity.AgendaEmpleado;
import com.milo.domain.entity.Cliente;
import com.milo.domain.entity.ClienteNegocio;
import com.milo.domain.entity.EmpleadoServicio;
import com.milo.domain.entity.Negocio;
import com.milo.domain.entity.Servicio;
import com.milo.domain.entity.Turno;
import com.milo.domain.entity.UsuarioNegocio;
import com.milo.domain.enums.EstadoNegocio;
import com.milo.domain.enums.EstadoTurno;
import com.milo.domain.enums.RolSistema;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.UUID;

/** Builders de entidades para los tests unitarios de la capa service (sin Spring ni BD). */
final class Fixtures {

    static final ZoneId ZONA = ZoneId.of("America/Argentina/Buenos_Aires");

    private Fixtures() {
    }

    /** Clock fijo en la zona de Argentina para la fecha y hora local indicadas. */
    static Clock clockEn(LocalDate fecha, LocalTime hora) {
        return Clock.fixed(ZonedDateTime.of(fecha, hora, ZONA).toInstant(), ZONA);
    }

    static Negocio negocio(boolean duracionDefinidaPorAdmin) {
        Negocio n = new Negocio();
        n.setId(UUID.randomUUID());
        n.setNombre("Estética Belgrano");
        n.setRubro("Estética");
        n.setDireccionLocal("Av. Cabildo 1234, CABA");
        n.setCantidadEmpleados(3);
        n.setDuracionDefinidaPorAdmin(duracionDefinidaPorAdmin);
        n.setEstado(EstadoNegocio.HABILITADO);
        n.setAceptoLey25326(true);
        n.setFechaConsentimiento(OffsetDateTime.parse("2026-01-01T10:00:00-03:00"));
        return n;
    }

    static Servicio servicio(Negocio negocio, String nombre, Integer duracion) {
        Servicio s = new Servicio();
        s.setId(UUID.randomUUID());
        s.setNegocio(negocio);
        s.setNombre(nombre);
        s.setMontoArs(new BigDecimal("15000.00"));
        s.setDuracionMinutos(duracion);
        s.setActivo(true);
        return s;
    }

    static UsuarioNegocio usuario(Negocio negocio, String nombre, RolSistema rol) {
        UsuarioNegocio u = new UsuarioNegocio();
        u.setId(UUID.randomUUID());
        u.setNegocio(negocio);
        u.setNombreCompleto(nombre);
        u.setEmail(nombre.toLowerCase().replace(' ', '.') + "@milo.test");
        u.setPasswordHash("$2a$10$hash");
        u.setRol(rol);
        u.setActivo(true);
        return u;
    }

    static UsuarioAutenticado autenticado(UsuarioNegocio u) {
        return new UsuarioAutenticado(u.getId(), u.getEmail(), u.getRol(), u.getNegocio().getId());
    }

    static EmpleadoServicio habilitacion(UsuarioNegocio empleado, Servicio servicio) {
        return new EmpleadoServicio(empleado, servicio, empleado.getNegocio());
    }

    static AgendaEmpleado franja(Negocio negocio, UsuarioNegocio empleado, Servicio servicio, int dia,
            String inicio, String fin, int intervalo, Integer duracionPersonalizada) {
        AgendaEmpleado a = new AgendaEmpleado();
        a.setId(UUID.randomUUID());
        a.setNegocio(negocio);
        a.setEmpleado(empleado);
        a.setServicio(servicio);
        a.setDiaSemana(dia);
        a.setHoraInicio(LocalTime.parse(inicio));
        a.setHoraFin(LocalTime.parse(fin));
        a.setIntervaloMinutos(intervalo);
        a.setDuracionPersonalizadaMinutos(duracionPersonalizada);
        return a;
    }

    static Turno turno(Negocio negocio, UsuarioNegocio empleado, Servicio servicio, LocalDate fecha,
            String inicio, String fin, EstadoTurno estado) {
        Turno t = new Turno();
        t.setId(UUID.randomUUID());
        t.setCodigoReserva("MILO-" + UUID.randomUUID().toString().substring(0, 6));
        t.setNegocio(negocio);
        t.setEmpleado(empleado);
        t.setServicio(servicio);
        t.setFecha(fecha);
        t.setHoraInicio(LocalTime.parse(inicio));
        t.setHoraFin(LocalTime.parse(fin));
        t.setEstado(estado);
        t.setMontoArs(servicio.getMontoArs());
        t.setLugar(negocio.getDireccionLocal());
        return t;
    }

    static Cliente cliente(String nombre, boolean anonimizado) {
        Cliente c = new Cliente();
        c.setId(UUID.randomUUID());
        c.setNombreCompleto(nombre);
        c.setEmail(nombre.toLowerCase().replace(' ', '.') + "@cliente.test");
        c.setTelefono("1155550000");
        c.setAceptoLey25326(true);
        c.setFechaConsentimiento(OffsetDateTime.parse("2026-02-01T10:00:00-03:00"));
        c.setAnonimizado(anonimizado);
        return c;
    }

    static ClienteNegocio vinculo(Cliente cliente, Negocio negocio, String notas) {
        ClienteNegocio cn = new ClienteNegocio(cliente, negocio, OffsetDateTime.parse("2026-03-01T10:00:00-03:00"));
        cn.setNotasInternas(notas);
        return cn;
    }
}
