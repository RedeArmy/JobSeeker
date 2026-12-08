package com.usac.jobseeker.cv.infrastructure.adapter.in.event;

import com.usac.jobseeker.common.application.outbox.KeysetBatchConsumer;
import com.usac.jobseeker.common.application.outbox.KeysetBatches;
import com.usac.jobseeker.cv.application.usecase.relinkcandidateskills.RelinkCandidateSkillsCommand;
import com.usac.jobseeker.cv.application.usecase.relinkcandidateskills.RelinkCandidateSkillsUseCase;
import com.usac.jobseeker.cv.domain.event.SkillTaxonomyImported;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Tras importar la taxonomía, recorre `candidate_skills` por tandas y las re-enlaza
 * (`tdd/cv-module.md` §10.9); repetirlo no cambia lo ya enlazado (idempotente).
 */
public class SkillTaxonomyRelinkConsumer extends KeysetBatchConsumer {

  private static final Logger LOG = LoggerFactory.getLogger(SkillTaxonomyRelinkConsumer.class);

  private final RelinkCandidateSkillsUseCase relink;

  public SkillTaxonomyRelinkConsumer(RelinkCandidateSkillsUseCase relink, int batchSize) {
    super("cv-relink-candidate-skills", SkillTaxonomyImported.EVENT_TYPE, batchSize);
    this.relink = relink;
  }

  @Override
  protected KeysetBatches.Batch batch(UUID after, int limit) {
    var done = relink.execute(new RelinkCandidateSkillsCommand(after, limit));
    return new KeysetBatches.Batch(done.last(), done.scanned(), done.changed());
  }

  @Override
  protected void finished(KeysetBatches.Batch total) {
    LOG.info(
        "event=candidate_skills_relinked scanned={} changed={} Habilidades re-enlazadas",
        total.scanned(),
        total.changed());
  }
}
