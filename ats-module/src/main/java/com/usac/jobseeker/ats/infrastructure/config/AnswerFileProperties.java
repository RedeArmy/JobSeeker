package com.usac.jobseeker.ats.infrastructure.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.util.unit.DataSize;

/**
 * Los límites de los archivos de respuesta (ADR-0021 §4): nada se codifica. `pendingMax` frena
 * subir sin postular; `orphan*` gobiernan la reconciliación de lo que nadie usa.
 */
@ConfigurationProperties("jobseeker.ats.files")
record AnswerFileProperties(
    @DefaultValue("5MB") DataSize maxSize,
    @DefaultValue("20") int pendingMax,
    @DefaultValue("24h") Duration orphanGrace,
    @DefaultValue("500") int orphanPageSize,
    @DefaultValue("10000") int orphanScanLimit,
    @DefaultValue("500") int orphanDeleteLimit,
    @DefaultValue("500") int orphanExpiredBatch) {}
