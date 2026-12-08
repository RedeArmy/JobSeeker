package com.usac.jobseeker.job.infrastructure.adapter.in.event;

import com.usac.jobseeker.common.application.outbox.KeysetBatches;
import com.usac.jobseeker.common.application.outbox.OutboxEvent;
import com.usac.jobseeker.common.application.outbox.OutboxEventConsumer;
import com.usac.jobseeker.cv.domain.event.SkillTaxonomyImported;
import com.usac.jobseeker.job.application.usecase.relinkjobrequirements.RelinkJobRequirementsCommand;
import com.usac.jobseeker.job.application.usecase.relinkjobrequirements.RelinkJobRequirementsUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Tras importar la taxonomía en `cv`, recorre los requisitos de habilidad por tandas y los
 * re-enlaza (`tdd/job-module.md` §10.8). Cada tanda es una transacción corta; si el proceso cae a
 * mitad, la bandeja reentrega el evento y se recorre de nuevo sin cambiar lo ya enlazado.
 */
public class SkillTaxonomyRelinkConsumer implements OutboxEventConsumer {

  private static final Logger LOG = LoggerFactory.getLogger(SkillTaxonomyRelinkConsumer.class);

  private final RelinkJobRequirementsUseCase relink;
  private final int batchSize;

  public SkillTaxonomyRelinkConsumer(RelinkJobRequirementsUseCase relink, int batchSize) {
    this.relink = relink;
    this.batchSize = batchSize;
  }

  @Override
  public String name() {
    return "job-relink-requirements";
  }

  @Override
  public boolean handles(String eventType) {
    return SkillTaxonomyImported.EVENT_TYPE.equals(eventType);
  }

  @Override
  public void consume(OutboxEvent event) {
    KeysetBatches.Batch total =
        KeysetBatches.walk(
            batchSize,
            previous -> {
              var done =
                  relink.execute(new RelinkJobRequirementsCommand(previous.last(), batchSize));
              return new KeysetBatches.Batch(done.last(), done.scanned(), done.changed());
            });
    LOG.info(
        "event=job_requirements_relinked scanned={} changed={} Requisitos re-enlazados",
        total.scanned(),
        total.changed());
  }
}
