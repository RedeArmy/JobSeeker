package com.usac.jobseeker.job.infrastructure.adapter.in.event;

import com.usac.jobseeker.common.application.outbox.OutboxEvent;
import com.usac.jobseeker.common.application.outbox.OutboxEventConsumer;
import com.usac.jobseeker.job.application.usecase.closereportedjobposting.CloseReportedJobPostingUseCase;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.json.JsonMapper;

/**
 * Cuando un operador actúa sobre una denuncia (`moderation.report_actioned`, contrato de `auth`,
 * REQ-P-05) y el objetivo es una vacante, se cierra. El tipo se nombra aquí y no se importa de
 * `auth`. Cerrar es idempotente: no necesita `processed_events`.
 */
public class ReportedJobPostingConsumer implements OutboxEventConsumer {

  private static final Logger LOG = LoggerFactory.getLogger(ReportedJobPostingConsumer.class);
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final String EVENT_TYPE = "moderation.report_actioned";
  private static final String TARGET_KIND = "JOB_POSTING";

  private final CloseReportedJobPostingUseCase close;

  public ReportedJobPostingConsumer(CloseReportedJobPostingUseCase close) {
    this.close = close;
  }

  @Override
  public String name() {
    return "job-close-reported-posting";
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
        close.execute(new JobPostingId(UUID.fromString(body.path("targetId").asString())));
      }
    } catch (IllegalArgumentException | tools.jackson.core.JacksonException _) {
      LOG.error("event=reported_posting_invalid Evento de denuncia sin un objetivo válido");
    }
  }
}
