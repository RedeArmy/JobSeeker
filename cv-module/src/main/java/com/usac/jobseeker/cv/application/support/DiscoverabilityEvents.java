package com.usac.jobseeker.cv.application.support;

import com.usac.jobseeker.common.application.outbox.OutboxEvent;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.domain.event.CandidateDiscoverabilityChanged;
import com.usac.jobseeker.cv.domain.event.ProfileUpdated;
import java.util.UUID;
import org.slf4j.MDC;

/**
 * El evento que avisa a `matching` de que lo descubrible de un perfil cambió, igual tanto si lo
 * cambió la persona como si lo retiró o devolvió un operador (TD-087, TD-089): `matching` solo
 * necesita saber que debe volver a leer la foto del perfil. Solo lleva identificadores (ADR-0016).
 */
public final class DiscoverabilityEvents {

  private DiscoverabilityEvents() {}

  public static OutboxEvent changed(UUID eventId, UUID profileId, UUID accountId, long version) {
    return new OutboxEvent(
        eventId,
        ProfileUpdated.CANDIDATE_AGGREGATE_TYPE,
        profileId,
        version,
        CandidateDiscoverabilityChanged.EVENT_TYPE,
        OutboxEvent.FIRST_EVENT_VERSION,
        CandidateDiscoverabilityChanged.payload(new AccountId(accountId), version),
        MDC.get("traceId"));
  }
}
