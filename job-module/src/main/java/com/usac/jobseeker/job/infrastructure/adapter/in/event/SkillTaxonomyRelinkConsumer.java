package com.usac.jobseeker.job.infrastructure.adapter.in.event;

import com.usac.jobseeker.common.application.outbox.KeysetBatchConsumer;
import com.usac.jobseeker.common.application.outbox.KeysetBatches;
import com.usac.jobseeker.cv.domain.event.SkillTaxonomyImported;
import com.usac.jobseeker.job.application.usecase.relinkjobrequirements.RelinkJobRequirementsCommand;
import com.usac.jobseeker.job.application.usecase.relinkjobrequirements.RelinkJobRequirementsUseCase;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Tras importar la taxonomía en `cv`, recorre los requisitos de habilidad por tandas y los
 * re-enlaza (`tdd/job-module.md` §10.8); repetirlo no cambia lo ya enlazado (idempotente).
 */
public class SkillTaxonomyRelinkConsumer extends KeysetBatchConsumer {

  private static final Logger LOG = LoggerFactory.getLogger(SkillTaxonomyRelinkConsumer.class);

  private final RelinkJobRequirementsUseCase relink;

  public SkillTaxonomyRelinkConsumer(RelinkJobRequirementsUseCase relink, int batchSize) {
    super("job-relink-requirements", SkillTaxonomyImported.EVENT_TYPE, batchSize);
    this.relink = relink;
  }

  @Override
  protected KeysetBatches.Batch batch(UUID after, int limit) {
    var done = relink.execute(new RelinkJobRequirementsCommand(after, limit));
    return new KeysetBatches.Batch(done.last(), done.scanned(), done.changed());
  }

  @Override
  protected void finished(KeysetBatches.Batch total) {
    LOG.info(
        "event=job_requirements_relinked scanned={} changed={} Requisitos re-enlazados",
        total.scanned(),
        total.changed());
  }
}
