package com.milo.service;

import com.milo.config.ClockConfig;
import com.milo.config.security.AuthContext;
import com.milo.domain.entity.AgendaEmpleado;
import com.milo.domain.entity.Cliente;
import com.milo.domain.entity.ClienteNegocio;
import com.milo.domain.entity.Turno;
import com.milo.domain.entity.UsuarioNegocio;
import com.milo.domain.enums.CanceladoPor;
import com.milo.domain.enums.EstadoTurno;
import com.milo.domain.enums.MetodoPago;
import com.milo.dto.metricas.MetricasAdminResponse;
import com.milo.dto.metricas.MetricasAdminResponse.BalanceCancelaciones;
import com.milo.dto.metricas.MetricasAdminResponse.Clientes;
import com.milo.dto.metricas.MetricasAdminResponse.ConteoYPorcentaje;
import com.milo.dto.metricas.MetricasAdminResponse.DemandaPorDia;
import com.milo.dto.metricas.MetricasAdminResponse.DemandaPorHora;
import com.milo.dto.metricas.MetricasAdminResponse.Economica;
import com.milo.dto.metricas.MetricasAdminResponse.IngresoPorEmpleado;
import com.milo.dto.metricas.MetricasAdminResponse.IngresoPorServicio;
import com.milo.dto.metricas.MetricasAdminResponse.MontoPorPeriodo;
import com.milo.dto.metricas.MetricasAdminResponse.MontoYCantidad;
import com.milo.dto.metricas.MetricasAdminResponse.MotivoCancelacion;
import com.milo.dto.metricas.MetricasAdminResponse.OcupacionEmpleado;
import com.milo.dto.metricas.MetricasAdminResponse.Operativa;
import com.milo.dto.metricas.MetricasAdminResponse.TopCliente;
import com.milo.exception.SolicitudInvalidaException;
import com.milo.repository.AgendaEmpleadoRepository;
import com.milo.repository.ClienteNegocioRepository;
import com.milo.repository.TurnoRepository;
import com.milo.repository.projection.ConteoPorCliente;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Tablero de métricas del ADMIN (docs/01 §3), siempre acotado al {@code negocioId} del JWT.
 *
 * <ul>
 *   <li><b>Período</b>: {@code [desde, hasta]} por fecha del turno; por defecto los últimos 30
 *       días hasta hoy; máximo {@value #RANGO_MAXIMO_DIAS} días.</li>
 *   <li><b>Económica</b>: mismo criterio de facturación que el Owner
 *       ({@link TurnoRepository#FACTURABLE}); la variación compara contra el período anterior
 *       de igual longitud. El ticket promedio es por reserva confirmada: facturación de los
 *       turnos {@code CONFIRMADO}/{@code EN_CURSO}/{@code FINALIZADO} dividida por su
 *       cantidad (excluye las cancelaciones con importe retenido).</li>
 *   <li><b>Operativa</b>: turnos "reales" (sin {@code PENDIENTE_PAGO} ni checkouts vencidos);
 *       ocupación = minutos reservados ({@code CONFIRMADO}, {@code EN_CURSO},
 *       {@code FINALIZADO}) / minutos de agenda configurados en el período (unión de franjas
 *       por empleado y día, para no contar dos veces franjas superpuestas de distintos
 *       servicios).</li>
 *   <li><b>Clientes</b>: sobre turnos pagados (con {@code metodoPago}); nuevos según
 *       {@code cliente_negocio.primer_turno_at}; retención histórica (2+ FINALIZADOS).</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class MetricasAdminService {

    public static final int RANGO_MAXIMO_DIAS = 366;
    static final int DIAS_POR_DEFECTO = 30;
    static final int TAMANIO_TOP = 5;
    static final int TAMANIO_RANKING_MOTIVOS = 10;
    static final List<EstadoTurno> ESTADOS_OPERATIVOS = List.of(EstadoTurno.CONFIRMADO, EstadoTurno.EN_CURSO,
            EstadoTurno.FINALIZADO, EstadoTurno.REPROGRAMADO, EstadoTurno.CANCELADO);
    static final Set<EstadoTurno> ESTADOS_QUE_OCUPAN =
            Set.of(EstadoTurno.CONFIRMADO, EstadoTurno.EN_CURSO, EstadoTurno.FINALIZADO);

    private static final BigDecimal CIEN = BigDecimal.valueOf(100);

    private final TurnoRepository turnoRepository;
    private final AgendaEmpleadoRepository agendaRepository;
    private final ClienteNegocioRepository clienteNegocioRepository;
    private final AuthContext authContext;
    private final Clock clock;

    /** @throws SolicitudInvalidaException (400) rango inválido o mayor a {@value #RANGO_MAXIMO_DIAS} días */
    @Transactional(readOnly = true)
    public MetricasAdminResponse obtener(LocalDate desde, LocalDate hasta) {
        UUID negocioId = authContext.negocioIdActual();
        LocalDate fin = hasta != null ? hasta : LocalDate.now(clock);
        LocalDate inicio = desde != null ? desde : fin.minusDays(DIAS_POR_DEFECTO - 1L);
        if (fin.isBefore(inicio)) {
            throw new SolicitudInvalidaException(TurnoService.CODIGO_RANGO_FECHAS_INVALIDO,
                    "La fecha 'hasta' no puede ser anterior a 'desde'.");
        }
        long dias = ChronoUnit.DAYS.between(inicio, fin) + 1;
        if (dias > RANGO_MAXIMO_DIAS) {
            throw new SolicitudInvalidaException(TurnoService.CODIGO_RANGO_FECHAS_INVALIDO,
                    "El período no puede superar los " + RANGO_MAXIMO_DIAS + " días.");
        }

        List<Turno> todos = turnoRepository.findDeNegocioEntreFechas(negocioId, inicio, fin);
        List<Turno> facturables = turnoRepository.findFacturablesDeNegocioEntre(negocioId, inicio, fin);
        BigDecimal anterior = noNulo(turnoRepository.facturacionDeNegocioEntre(negocioId, inicio.minusDays(dias),
                inicio.minusDays(1)));
        List<Turno> reales = todos.stream().filter(MetricasAdminService::esReal).toList();

        return new MetricasAdminResponse(negocioId, inicio, fin, OffsetDateTime.now(clock),
                economica(facturables, todos, anterior, inicio, fin),
                operativa(negocioId, reales, inicio, fin),
                clientes(negocioId, reales, facturables, inicio, fin));
    }

    // ------------------------------------------------------------------
    // Económica
    // ------------------------------------------------------------------

    private Economica economica(List<Turno> facturables, List<Turno> todos, BigDecimal anterior, LocalDate inicio,
            LocalDate fin) {
        BigDecimal total = suma(facturables);
        long cantidad = facturables.size();
        BigDecimal variacion = anterior.signum() == 0 ? null
                : total.subtract(anterior).multiply(CIEN).divide(anterior, 2, RoundingMode.HALF_UP);
        // Ticket promedio "por reserva confirmada" (docs/01 §3): solo turnos CONFIRMADO/EN_CURSO/
        // FINALIZADO. Las cancelaciones con importe retenido suman a la facturación y al balance
        // de cancelaciones, pero no son una reserva atendida: no entran en el promedio.
        List<Turno> confirmadas = facturables.stream()
                .filter(t -> ESTADOS_QUE_OCUPAN.contains(t.getEstado()))
                .toList();
        BigDecimal ticket = confirmadas.isEmpty() ? BigDecimal.ZERO.setScale(2)
                : suma(confirmadas).divide(BigDecimal.valueOf(confirmadas.size()), 2, RoundingMode.HALF_UP);

        List<MontoPorPeriodo> porDia = serie(facturables, inicio, fin, f -> f, f -> f.plusDays(1));
        List<MontoPorPeriodo> porSemana = serie(facturables, inicio, fin,
                f -> f.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)), f -> f.plusWeeks(1));
        List<MontoPorPeriodo> porMes = serie(facturables, inicio, fin, f -> f.withDayOfMonth(1), f -> f.plusMonths(1));

        List<IngresoPorServicio> porServicio = agrupar(facturables, t -> t.getServicio().getId()).values().stream()
                .map(g -> new IngresoPorServicio(g.get(0).getServicio().getId(), g.get(0).getServicio().getNombre(),
                        suma(g), g.size()))
                .sorted(Comparator.comparing(IngresoPorServicio::total).reversed()
                        .thenComparing(IngresoPorServicio::servicioNombre))
                .toList();
        List<IngresoPorEmpleado> porEmpleado = agrupar(facturables, t -> t.getEmpleado().getId()).values().stream()
                .map(g -> new IngresoPorEmpleado(g.get(0).getEmpleado().getId(),
                        g.get(0).getEmpleado().getNombreCompleto(), suma(g), g.size()))
                .sorted(Comparator.comparing(IngresoPorEmpleado::total).reversed()
                        .thenComparing(IngresoPorEmpleado::empleadoNombre))
                .toList();

        Map<MetodoPago, MontoYCantidad> porMedio = new EnumMap<>(MetodoPago.class);
        for (MetodoPago metodo : MetodoPago.values()) {
            List<Turno> delMedio = facturables.stream().filter(t -> t.getMetodoPago() == metodo).toList();
            porMedio.put(metodo, new MontoYCantidad(suma(delMedio), delMedio.size()));
        }

        List<Turno> retenidos = todos.stream()
                .filter(t -> t.getEstado() == EstadoTurno.CANCELADO && t.getCanceladoPor() == CanceladoPor.CLIENTE
                        && t.getMetodoPago() != null && !t.isReembolsado())
                .toList();
        List<Turno> reembolsados = todos.stream()
                .filter(t -> t.getEstado() == EstadoTurno.CANCELADO && t.isReembolsado()
                        && (t.getCanceladoPor() == CanceladoPor.EMPLEADO || t.getCanceladoPor() == CanceladoPor.ADMIN))
                .toList();
        BigDecimal montoRetenido = suma(retenidos);
        BigDecimal montoReembolsado = suma(reembolsados);
        BalanceCancelaciones balance = new BalanceCancelaciones(montoRetenido, retenidos.size(), montoReembolsado,
                reembolsados.size(), montoRetenido.subtract(montoReembolsado));

        return new Economica(total, anterior, variacion, cantidad, ticket, porDia, porSemana, porMes, porServicio,
                porEmpleado, porMedio, balance);
    }

    // ------------------------------------------------------------------
    // Operativa
    // ------------------------------------------------------------------

    private Operativa operativa(UUID negocioId, List<Turno> reales, LocalDate inicio, LocalDate fin) {
        long total = reales.size();
        Map<EstadoTurno, ConteoYPorcentaje> porEstado = new LinkedHashMap<>();
        for (EstadoTurno estado : ESTADOS_OPERATIVOS) {
            long cantidad = reales.stream().filter(t -> t.getEstado() == estado).count();
            porEstado.put(estado, new ConteoYPorcentaje(cantidad, porcentaje(cantidad, total)));
        }
        long esperando = reales.stream().filter(ReglasTurno::esperandoDecisionCliente).count();

        Map<String, MotivoCancelacion> motivos = new HashMap<>();
        reales.stream()
                .filter(t -> t.getEstado() == EstadoTurno.CANCELADO || ReglasTurno.esperandoDecisionCliente(t))
                .filter(t -> t.getMotivoCancelacion() != null)
                .forEach(t -> motivos.merge(t.getCanceladoPor() + "|" + t.getMotivoCancelacion(),
                        new MotivoCancelacion(t.getCanceladoPor(), t.getMotivoCancelacion(), 1),
                        (a, b) -> new MotivoCancelacion(a.canceladoPor(), a.motivo(), a.cantidad() + 1)));
        List<MotivoCancelacion> ranking = motivos.values().stream()
                .sorted(Comparator.comparingLong(MotivoCancelacion::cantidad).reversed()
                        .thenComparing(MotivoCancelacion::motivo))
                .limit(TAMANIO_RANKING_MOTIVOS)
                .toList();

        List<Turno> demanda = reales.stream().filter(t -> t.getEstado() != EstadoTurno.REPROGRAMADO).toList();
        Map<Integer, Long> porHora = new TreeMap<>(demanda.stream()
                .collect(Collectors.groupingBy(t -> t.getHoraInicio().getHour(), Collectors.counting())));
        List<DemandaPorHora> demandaPorHora = porHora.entrySet().stream()
                .map(e -> new DemandaPorHora(e.getKey(), e.getValue()))
                .toList();
        List<DemandaPorDia> demandaPorDia = new ArrayList<>();
        for (DayOfWeek dia : DayOfWeek.values()) {
            demandaPorDia.add(new DemandaPorDia(dia, demanda.stream().filter(t -> t.getFecha().getDayOfWeek() == dia).count()));
        }

        return new Operativa(total, porEstado,
                porcentaje(porEstado.get(EstadoTurno.CANCELADO).cantidad(), total),
                porcentaje(porEstado.get(EstadoTurno.REPROGRAMADO).cantidad(), total),
                esperando, ranking, ocupacion(negocioId, reales, inicio, fin), demandaPorHora, demandaPorDia);
    }

    private List<OcupacionEmpleado> ocupacion(UUID negocioId, List<Turno> reales, LocalDate inicio, LocalDate fin) {
        Map<UUID, UsuarioNegocio> empleados = new HashMap<>();
        Map<UUID, Map<Integer, List<int[]>>> franjasPorEmpleado = new HashMap<>();
        for (AgendaEmpleado franja : agendaRepository.findDeNegocio(negocioId)) {
            UsuarioNegocio empleado = franja.getEmpleado();
            empleados.putIfAbsent(empleado.getId(), empleado);
            franjasPorEmpleado.computeIfAbsent(empleado.getId(), id -> new HashMap<>())
                    .computeIfAbsent(franja.getDiaSemana(), d -> new ArrayList<>())
                    .add(new int[] {minutos(franja.getHoraInicio()), minutos(franja.getHoraFin())});
        }

        Map<UUID, Long> reservados = new HashMap<>();
        for (Turno t : reales) {
            if (ESTADOS_QUE_OCUPAN.contains(t.getEstado())) {
                empleados.putIfAbsent(t.getEmpleado().getId(), t.getEmpleado());
                reservados.merge(t.getEmpleado().getId(),
                        (long) (minutos(t.getHoraFin()) - minutos(t.getHoraInicio())), Long::sum);
            }
        }

        Map<Integer, Long> diasPorSemana = new HashMap<>();
        for (LocalDate f = inicio; !f.isAfter(fin); f = f.plusDays(1)) {
            diasPorSemana.merge(f.getDayOfWeek().getValue(), 1L, Long::sum);
        }

        return empleados.values().stream()
                .map(e -> {
                    long disponibles = 0;
                    for (Map.Entry<Integer, List<int[]>> dia : franjasPorEmpleado.getOrDefault(e.getId(), Map.of())
                            .entrySet()) {
                        disponibles += minutosUnion(dia.getValue()) * diasPorSemana.getOrDefault(dia.getKey(), 0L);
                    }
                    long ocupados = reservados.getOrDefault(e.getId(), 0L);
                    return new OcupacionEmpleado(e.getId(), e.getNombreCompleto(), ocupados, disponibles,
                            porcentaje(ocupados, disponibles));
                })
                .sorted(Comparator.comparing(OcupacionEmpleado::empleadoNombre))
                .toList();
    }

    // ------------------------------------------------------------------
    // Clientes
    // ------------------------------------------------------------------

    private Clientes clientes(UUID negocioId, List<Turno> reales, List<Turno> facturables, LocalDate inicio,
            LocalDate fin) {
        List<Turno> pagados = reales.stream()
                .filter(t -> t.getMetodoPago() != null && t.getEstado() != EstadoTurno.REPROGRAMADO)
                .toList();
        Map<UUID, Cliente> atendidos = new LinkedHashMap<>();
        pagados.forEach(t -> atendidos.putIfAbsent(t.getCliente().getId(), t.getCliente()));

        List<ClienteNegocio> cartera = clienteNegocioRepository.findCarteraDeNegocio(negocioId);
        Map<UUID, OffsetDateTime> primerTurno = new HashMap<>();
        cartera.forEach(cn -> primerTurno.put(cn.getCliente().getId(), cn.getPrimerTurnoAt()));
        long nuevos = atendidos.keySet().stream()
                .filter(id -> {
                    OffsetDateTime primero = primerTurno.get(id);
                    if (primero == null) {
                        return true;
                    }
                    LocalDate fecha = primero.atZoneSameInstant(ClockConfig.ZONA_ARGENTINA).toLocalDate();
                    return !fecha.isBefore(inicio) && !fecha.isAfter(fin);
                })
                .count();

        Set<UUID> enCartera = new HashSet<>(primerTurno.keySet());
        long retenidos = turnoRepository.contarFinalizadosPorCliente(negocioId).stream()
                .filter(c -> c.getTotal() != null && c.getTotal() >= 2 && enCartera.contains(c.getClienteId()))
                .map(ConteoPorCliente::getClienteId)
                .count();

        Map<UUID, BigDecimal> gasto = new HashMap<>();
        facturables.forEach(t -> gasto.merge(t.getCliente().getId(), noNulo(t.getMontoArs()), BigDecimal::add));
        Map<UUID, Long> frecuencia = pagados.stream()
                .collect(Collectors.groupingBy(t -> t.getCliente().getId(), Collectors.counting()));
        Map<UUID, Cliente> conGasto = new HashMap<>(atendidos);
        facturables.forEach(t -> conGasto.putIfAbsent(t.getCliente().getId(), t.getCliente()));

        Function<Cliente, TopCliente> aTop = c -> new TopCliente(c.getId(),
                c.isAnonimizado() ? CarteraClienteService.NOMBRE_ANONIMIZADO : c.getNombreCompleto(),
                frecuencia.getOrDefault(c.getId(), 0L), gasto.getOrDefault(c.getId(), BigDecimal.ZERO));
        List<TopCliente> topFrecuencia = atendidos.values().stream().map(aTop)
                .sorted(Comparator.comparingLong(TopCliente::turnos).reversed()
                        .thenComparing(TopCliente::gastoTotal, Comparator.reverseOrder())
                        .thenComparing(TopCliente::nombre))
                .limit(TAMANIO_TOP)
                .toList();
        List<TopCliente> topGasto = conGasto.values().stream().map(aTop)
                .filter(t -> t.gastoTotal().signum() > 0)
                .sorted(Comparator.comparing(TopCliente::gastoTotal).reversed()
                        .thenComparing(TopCliente::nombre))
                .limit(TAMANIO_TOP)
                .toList();

        return new Clientes(atendidos.size(), nuevos, atendidos.size() - nuevos, cartera.size(), retenidos,
                porcentaje(retenidos, cartera.size()), topFrecuencia, topGasto);
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    /** Turno "real": excluye checkouts en curso y los vencidos sin pagar. */
    static boolean esReal(Turno t) {
        return t.getEstado() != EstadoTurno.PENDIENTE_PAGO && t.getCanceladoPor() != CanceladoPor.SISTEMA_EXPIRACION;
    }

    /** Serie completa del período (incluye períodos en 0) agrupando por la clave de período. */
    private static List<MontoPorPeriodo> serie(List<Turno> turnos, LocalDate inicio, LocalDate fin,
            Function<LocalDate, LocalDate> clave, Function<LocalDate, LocalDate> siguiente) {
        Map<LocalDate, List<Turno>> grupos = turnos.stream()
                .collect(Collectors.groupingBy(t -> clave.apply(t.getFecha()), TreeMap::new, Collectors.toList()));
        List<MontoPorPeriodo> serie = new ArrayList<>();
        for (LocalDate p = clave.apply(inicio); !p.isAfter(fin); p = siguiente.apply(p)) {
            List<Turno> grupo = grupos.getOrDefault(p, List.of());
            serie.add(new MontoPorPeriodo(p, suma(grupo), grupo.size()));
        }
        return serie;
    }

    private static <K> Map<K, List<Turno>> agrupar(List<Turno> turnos, Function<Turno, K> clave) {
        return turnos.stream().collect(Collectors.groupingBy(clave, LinkedHashMap::new, Collectors.toList()));
    }

    /** Minutos cubiertos por la unión de intervalos {@code [inicio, fin)}. */
    static long minutosUnion(List<int[]> intervalos) {
        List<int[]> ordenados = intervalos.stream().sorted(Comparator.comparingInt(i -> i[0])).toList();
        long total = 0;
        int inicio = -1;
        int fin = -1;
        for (int[] i : ordenados) {
            if (i[0] > fin) {
                total += Math.max(0, fin - inicio);
                inicio = i[0];
                fin = i[1];
            } else {
                fin = Math.max(fin, i[1]);
            }
        }
        total += Math.max(0, fin - inicio);
        return total;
    }

    private static BigDecimal suma(List<Turno> turnos) {
        return turnos.stream().map(Turno::getMontoArs).filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
    }

    static BigDecimal porcentaje(long parte, long total) {
        if (total <= 0) {
            return null;
        }
        return BigDecimal.valueOf(parte).multiply(CIEN).divide(BigDecimal.valueOf(total), 2, RoundingMode.HALF_UP);
    }

    private static int minutos(LocalTime hora) {
        return hora.toSecondOfDay() / 60;
    }

    private static BigDecimal noNulo(BigDecimal valor) {
        return valor == null ? BigDecimal.ZERO : valor.setScale(2, RoundingMode.HALF_UP);
    }
}
