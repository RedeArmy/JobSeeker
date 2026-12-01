package com.usac.jobseeker.matching.infrastructure.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * El vector de la consulta de búsqueda (ADR-0023): nada se codifica. `timeout` es corto a
 * propósito; el del cálculo de los vectores guardados es otro.
 */
@ConfigurationProperties("jobseeker.matching.search")
public record QuerySearchProperties(
    @DefaultValue("800ms") Duration timeout,
    @DefaultValue("50") int neighbours,
    @DefaultValue("0.45") double minSimilarity,
    @DefaultValue("2") int maxConcurrent,
    @DefaultValue("30s") Duration cooldown,
    @DefaultValue("200") int cacheSize,
    @DefaultValue("Instruct: Given a job search query, retrieve relevant job postings Query: ")
        String instruction) {}
