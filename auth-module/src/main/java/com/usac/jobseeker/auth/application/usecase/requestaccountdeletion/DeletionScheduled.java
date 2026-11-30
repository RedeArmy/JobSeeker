package com.usac.jobseeker.auth.application.usecase.requestaccountdeletion;

import java.time.Instant;

/** La solicitud registrada: hasta cuándo se puede cancelar volviendo a iniciar sesión. */
public record DeletionScheduled(Instant requestedAt, Instant scheduledAnonymizationAt) {}
