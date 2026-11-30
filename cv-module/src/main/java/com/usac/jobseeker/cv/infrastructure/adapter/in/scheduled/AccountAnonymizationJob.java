package com.usac.jobseeker.cv.infrastructure.adapter.in.scheduled;

import com.usac.jobseeker.cv.application.usecase.anonymizeexpiredaccountdeletions.AnonymizeExpiredAccountDeletionsUseCase;
import java.util.Objects;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Dispara el lote de anonimización (BR-DATA-05). El `@Scheduled` vive aquí y no en el caso de uso
 * (ARCH-09). Cada hora basta: el plazo se mide en días, y una pasada perdida la recoge la
 * siguiente.
 */
public class AccountAnonymizationJob {

  private final AnonymizeExpiredAccountDeletionsUseCase anonymize;

  public AccountAnonymizationJob(AnonymizeExpiredAccountDeletionsUseCase anonymize) {
    this.anonymize = Objects.requireNonNull(anonymize, "anonymize");
  }

  @Scheduled(
      initialDelayString = "${jobseeker.cv.account-anonymization-initial-delay:10m}",
      fixedDelayString = "${jobseeker.cv.account-anonymization-interval:1h}")
  public void run() {
    anonymize.execute();
  }
}
