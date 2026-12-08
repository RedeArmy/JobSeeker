package com.usac.jobseeker.cv.infrastructure.adapter.in.event;

import com.usac.jobseeker.common.application.outbox.KeysetBatches;
import com.usac.jobseeker.common.application.outbox.OutboxEvent;
import com.usac.jobseeker.common.application.outbox.OutboxEventConsumer;
import com.usac.jobseeker.cv.application.usecase.relinkcandidateskills.RelinkCandidateSkillsCommand;
import com.usac.jobseeker.cv.application.usecase.relinkcandidateskills.RelinkCandidateSkillsUseCase;
import com.usac.jobseeker.cv.domain.event.SkillTaxonomyImported;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Tras importar la taxonomía, recorre `candidate_skills` por tandas y las re-enlaza
 * (`tdd/cv-module.md` §10.9). Cada tanda es una transacción corta; si el proceso cae a mitad, la
 * bandeja reentrega el evento y se recorre de nuevo, lo que no cambia lo ya enlazado (idempotente).
 */
public class SkillTaxonomyRelinkConsumer implements OutboxEventConsumer {

  private static final Logger LOG = LoggerFactory.getLogger(SkillTaxonomyRelinkConsumer.class);

  private final RelinkCandidateSkillsUseCase relink;
  private final int batchSize;

  public SkillTaxonomyRelinkConsumer(RelinkCandidateSkillsUseCase relink, int batchSize) {
    this.relink = relink;
    this.batchSize = batchSize;
  }

  @Override
  public String name() {
    return "cv-relink-candidate-skills";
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
                  relink.execute(new RelinkCandidateSkillsCommand(previous.last(), batchSize));
              return new KeysetBatches.Batch(done.last(), done.scanned(), done.changed());
            });
    LOG.info(
        "event=candidate_skills_relinked scanned={} changed={} Habilidades re-enlazadas",
        total.scanned(),
        total.changed());
  }
}
