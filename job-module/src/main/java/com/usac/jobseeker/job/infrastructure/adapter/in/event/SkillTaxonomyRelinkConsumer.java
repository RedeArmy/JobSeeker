package com.usac.jobseeker.job.infrastructure.adapter.in.event;

import com.usac.jobseeker.common.application.outbox.OutboxEvent;
import com.usac.jobseeker.common.application.outbox.OutboxEventConsumer;
import com.usac.jobseeker.cv.domain.event.SkillTaxonomyImported;
import com.usac.jobseeker.job.application.usecase.relinkjobrequirements.RelinkJobRequirementsCommand;
import com.usac.jobseeker.job.application.usecase.relinkjobrequirements.RelinkJobRequirementsUseCase;
import com.usac.jobseeker.job.application.usecase.relinkjobrequirements.RelinkedRequirements;
import java.util.UUID;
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
    UUID after = null;
    int scanned = 0;
    int changed = 0;
    RelinkedRequirements batch;
    do {
      batch = relink.execute(new RelinkJobRequirementsCommand(after, batchSize));
      after = batch.last();
      scanned += batch.scanned();
      changed += batch.changed();
    } while (batch.scanned() == batchSize);
    LOG.info(
        "event=job_requirements_relinked scanned={} changed={} Requisitos re-enlazados",
        scanned,
        changed);
  }
}
