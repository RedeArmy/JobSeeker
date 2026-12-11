package com.usac.jobseeker.cv.infrastructure.adapter.in.event;

import com.usac.jobseeker.common.application.outbox.OutboxEvent;
import com.usac.jobseeker.common.application.outbox.OutboxEventConsumer;
import com.usac.jobseeker.cv.application.usecase.hidereportedprofile.HideReportedProfileUseCase;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.json.JsonMapper;

/**
 * Cuando un operador actúa sobre una denuncia (`moderation.report_actioned`, contrato de `auth`,
 * REQ-P-05) y el objetivo es un perfil, se retira de los sugeridos. El tipo se nombra aquí y no se
 * importa de `auth`. Retirar es idempotente: no necesita `processed_events`.
 */
public class ReportedProfileConsumer implements OutboxEventConsumer {

  private static final Logger LOG = LoggerFactory.getLogger(ReportedProfileConsumer.class);
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final String EVENT_TYPE = "moderation.report_actioned";
  private static final String TARGET_KIND = "PROFILE";

  private final HideReportedProfileUseCase hide;

  public ReportedProfileConsumer(HideReportedProfileUseCase hide) {
    this.hide = hide;
  }

  @Override
  public String name() {
    return "cv-hide-reported-profile";
  }

  @Override
  public boolean handles(String eventType) {
    return EVENT_TYPE.equals(eventType);
  }

  @Override
  public void consume(OutboxEvent event) {
    try {
      var body = JSON.readTree(event.payload());
      if (TARGET_KIND.equals(body.path("targetKind").asString())) {
        hide.execute(UUID.fromString(body.path("targetId").asString()));
      }
    } catch (IllegalArgumentException | tools.jackson.core.JacksonException _) {
      LOG.error("event=reported_profile_invalid Evento de denuncia sin un objetivo válido");
    }
  }
}
