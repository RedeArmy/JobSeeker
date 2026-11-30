package com.usac.jobseeker.auth.application.usecase.retrypendingidentityerasures;

import com.usac.jobseeker.auth.application.support.AccountDeletionStorePort;
import com.usac.jobseeker.auth.application.usecase.eraseclavarisidentity.EraseClavarisIdentityCommand;
import com.usac.jobseeker.auth.application.usecase.eraseclavarisidentity.EraseClavarisIdentityUseCase;
import com.usac.jobseeker.auth.application.usecase.eraseclavarisidentity.IdentityErasurePendingException;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.List;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). El borrado en Clavaris no
 * puede darse por perdido: la bandeja de salida abandona un evento tras unos minutos, y una clave
 * sin configurar o un Clavaris caído más tiempo dejarían la identidad sin borrar para siempre
 * (BR-DATA-06). Este recorrido sale del estado guardado, no de un evento, así que insiste hasta que
 * conste el borrado.
 *
 * <p>Sin transacción propia: cada borrado es una llamada HTTP y una escritura (ADR-0016). Las que
 * fallan van al final de la siguiente pasada porque se recorren por antigüedad con un tope amplio.
 */
public class RetryPendingIdentityErasuresService implements RetryPendingIdentityErasuresUseCase {

  private static final Logger LOG =
      LoggerFactory.getLogger(RetryPendingIdentityErasuresService.class);
  private static final String USE_CASE = "retry_pending_identity_erasures";

  private final AccountDeletionStorePort accounts;
  private final EraseClavarisIdentityUseCase erase;
  private final UseCaseMetricsPort metrics;
  private final int batchSize;

  public RetryPendingIdentityErasuresService(
      AccountDeletionStorePort accounts,
      EraseClavarisIdentityUseCase erase,
      UseCaseMetricsPort metrics,
      int batchSize) {
    this.accounts = Objects.requireNonNull(accounts, "accounts");
    this.erase = Objects.requireNonNull(erase, "erase");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    if (batchSize <= 0) {
      throw new IllegalArgumentException("el tamaño del lote debe ser positivo");
    }
    this.batchSize = batchSize;
  }

  @Override
  public Result execute() {
    List<AccountId> pending = accounts.findPendingErasures(batchSize);
    int erased = 0;
    for (AccountId account : pending) {
      try {
        erase.execute(new EraseClavarisIdentityCommand(account));
        erased++;
      } catch (IdentityErasurePendingException pendingStill) {
        // Ya queda contado por el caso de uso; se reintenta en la próxima pasada.
        LOG.debug("event=identity_erasure_retry_failed {}", pendingStill.getMessage());
      }
    }
    Result result = new Result(pending.size(), erased, pending.size() - erased);
    if (result.stillPending() > 0) {
      LOG.warn(
          "event=identity_erasures_pending found={} erased={} pending={} Quedan identidades sin"
              + " borrar en Clavaris",
          result.found(),
          result.erased(),
          result.stillPending());
    }
    metrics.count(USE_CASE, result.stillPending() > 0 ? "pending" : "clean");
    return result;
  }
}
