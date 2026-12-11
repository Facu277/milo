package com.milo.controller;

import com.milo.dto.metricas.MetricasAdminResponse;
import com.milo.service.MetricasAdminService;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Tablero de métricas del negocio del ADMIN (docs/01 §3). */
@RestController
@RequestMapping("/api/v1/admin/metricas")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminMetricasController {

    private final MetricasAdminService metricasAdminService;

    /** Por defecto, los últimos 30 días hasta hoy. */
    @GetMapping
    public MetricasAdminResponse obtener(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        return metricasAdminService.obtener(desde, hasta);
    }
}
