package com.usac.jobseeker.auth.infrastructure.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Los plazos de la medición de producto (tdd/product-measurement.md §2). */
@ConfigurationProperties("jobseeker.auth.measurement")
public record MeasurementProperties(
    @DefaultValue("14d") Duration surveyAfter,
    @DefaultValue("90d") Duration surveyEvery,
    @DefaultValue("24") int activeFromDay,
    @DefaultValue("30") int activeToDay) {}
