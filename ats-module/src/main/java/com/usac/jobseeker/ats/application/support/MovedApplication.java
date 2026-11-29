package com.usac.jobseeker.ats.application.support;

import com.usac.jobseeker.ats.domain.model.Application;
import java.time.Instant;
import java.util.UUID;

/** Cómo quedó una postulación tras un movimiento del reclutador, con su versión nueva. */
public record MovedApplication(
    UUID applicationId,
    String status,
    String stage,
    String rejectionReason,
    long version,
    Instant updatedAt) {

  public static MovedApplication of(Application application) {
    return new MovedApplication(
        application.id().value(),
        application.status().name(),
        application.stage().name(),
        application.rejectionReason() == null ? null : application.rejectionReason().name(),
        application.version(),
        application.updatedAt());
  }
}
