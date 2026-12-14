package com.usac.jobseeker.cv.infrastructure.adapter.in.event;

import com.usac.jobseeker.common.application.outbox.KeysetBatchConsumer;
import com.usac.jobseeker.common.application.outbox.KeysetBatches;
import com.usac.jobseeker.cv.application.usecase.relinkexperienceemployers.RelinkExperienceEmployersCommand;
import com.usac.jobseeker.cv.application.usecase.relinkexperienceemployers.RelinkExperienceEmployersUseCase;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Cuando cambian los nombres con que se reconoce una empresa (`company.aliases_changed`) o aparece
 * una nueva (`company.member_joined`, que registra su nombre propio), recorre las experiencias por
 * tandas y las re-enlaza (ADR-0035 D4). Los tipos de evento se nombran aquí y no se importan de
 * `auth`; repetirlo no cambia lo ya enlazado (idempotente).
 */
public class EmployerRelinkConsumer extends KeysetBatchConsumer {

  private static final Logger LOG = LoggerFactory.getLogger(EmployerRelinkConsumer.class);

  private final RelinkExperienceEmployersUseCase relink;

  public EmployerRelinkConsumer(
      String name, String eventType, RelinkExperienceEmployersUseCase relink, int batchSize) {
    super(name, eventType, batchSize);
    this.relink = relink;
  }

  @Override
  protected KeysetBatches.Batch batch(UUID after, int limit) {
    var done = relink.execute(new RelinkExperienceEmployersCommand(after, limit));
    return new KeysetBatches.Batch(done.last(), done.scanned(), done.changed());
  }

  @Override
  protected void finished(KeysetBatches.Batch total) {
    LOG.info(
        "event=experience_employers_relinked scanned={} changed={} Empleos re-enlazados",
        total.scanned(),
        total.changed());
  }
}
