package com.usac.jobseeker.cv.application.usecase.anonymizeexpiredaccountdeletions;

import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.List;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). BR-DATA-05: al vencer el
 * plazo se anonimiza, nunca se borra; las postulaciones y los puntajes quedan con el perfil ya
 * anonimizado. Recorre por condición vencida, no por «tick» exacto (`domain-model.md` §4.2): una
 * pasada que no corrió la recoge la siguiente.
 *
 * <p>Sin transacción propia: cada cuenta lleva la suya ({@link AnonymizeExpiredAccount}), para que
 * una que falla no deshaga a las demás ni las bloquee.
 */
public class AnonymizeExpiredAccountDeletionsService
    implements AnonymizeExpiredAccountDeletionsUseCase {

  private static final Logger LOG =
      LoggerFactory.getLogger(AnonymizeExpiredAccountDeletionsService.class);
  private static final String USE_CASE = "anonymize_expired_account_deletions";

  private final AccountDeletionsPort accounts;
  private final AnonymizeExpiredAccount step;
  private final UseCaseMetricsPort metrics;
  private final int batchSize;

  public AnonymizeExpiredAccountDeletionsService(
      AccountDeletionsPort accounts,
      AnonymizeExpiredAccount step,
      UseCaseMetricsPort metrics,
      int batchSize) {
    this.accounts = Objects.requireNonNull(accounts, "accounts");
    this.step = Objects.requireNonNull(step, "step");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    if (batchSize <= 0) {
      throw new IllegalArgumentException("el tamaño del lote debe ser positivo");
    }
    this.batchSize = batchSize;
  }

  @Override
  @SuppressWarnings("PMD.AvoidCatchingGenericException") // una cuenta rota no detiene a las demás
  public Result execute() {
    List<AccountId> expired = accounts.expired(batchSize);
    int anonymized = 0;
    int skipped = 0;
    int failed = 0;
    for (AccountId account : expired) {
      try {
        if (step.anonymize(account)) {
          anonymized++;
        } else {
          skipped++;
        }
      } catch (RuntimeException failure) { // NOPMD: se registra y la próxima pasada la reintenta
        failed++;
        LOG.error(
            "event=account_anonymization_failed reason={} No se pudo anonimizar una cuenta",
            failure.getClass().getSimpleName());
      }
    }
    if (!expired.isEmpty()) {
      LOG.info(
          "event=account_anonymization found={} anonymized={} skipped={} failed={} Pasada del"
              + " lote de anonimización",
          expired.size(),
          anonymized,
          skipped,
          failed);
    }
    metrics.count(USE_CASE, failed > 0 ? "partial" : "ok");
    return new Result(expired.size(), anonymized, skipped, failed);
  }
}
