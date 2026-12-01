package com.usac.jobseeker.auth.application.usecase.eraseclavarisidentity;

import com.usac.jobseeker.auth.application.support.AccountDeletionStorePort;
import com.usac.jobseeker.auth.domain.model.DeletionStatus;
import com.usac.jobseeker.common.application.audit.AuditEntry;
import com.usac.jobseeker.common.application.audit.AuditPort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import java.time.Clock;
import java.util.Map;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). BR-DATA-06: anonimizar solo
 * en JobSeeker dejaría el correo y la forma de entrar en Clavaris. Sin transacción a propósito: la
 * llamada HTTP no puede retener una conexión ni ir dentro de una (ADR-0016), y cada escritura es
 * una sola sentencia.
 *
 * <p>Idempotente sin oráculo (D4): no hace nada si ya consta un 2xx o el webhook ya dijo que la
 * identidad no existe; un 403 no se toma por éxito, porque Clavaris responde igual a una cuenta
 * ajena que a una ya borrada.
 */
public class EraseClavarisIdentityService implements EraseClavarisIdentityUseCase {

  private static final Logger LOG = LoggerFactory.getLogger(EraseClavarisIdentityService.class);
  private static final String USE_CASE = "erase_clavaris_identity";

  private final AccountDeletionStorePort accounts;
  private final IdentityErasurePort clavaris;
  private final UseCaseMetricsPort metrics;
  private final Clock clock;

  private final AuditPort audit;

  public EraseClavarisIdentityService(
      AccountDeletionStorePort accounts,
      IdentityErasurePort clavaris,
      UseCaseMetricsPort metrics,
      Clock clock,
      AuditPort audit) {
    this.accounts = Objects.requireNonNull(accounts, "accounts");
    this.clavaris = Objects.requireNonNull(clavaris, "clavaris");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.audit = Objects.requireNonNull(audit, "audit");
  }

  @Override
  public void execute(EraseClavarisIdentityCommand command) {
    var state = accounts.erasureState(command.account());
    if (state.isEmpty() || state.get().deletionStatus() != DeletionStatus.ANONYMIZED) {
      // Solo una cuenta anonimizada se borra en Clavaris; un evento sin ella no mejora
      // reintentando.
      metrics.count(USE_CASE, "not_anonymized");
      LOG.error("event=identity_erasure_skipped La cuenta del evento no está anonimizada");
      return;
    }
    if (state.get().identityGone()) {
      metrics.count(USE_CASE, "already_erased");
      return;
    }
    IdentityErasurePort.Outcome outcome = clavaris.erase(command.account());
    if (outcome == IdentityErasurePort.Outcome.ERASED) {
      accounts.markIdentityErased(command.account(), clock.instant());
      // Lo hace un proceso: el actor es la propia cuenta y la acción dice qué pasó.
      audit.append(
          new AuditEntry(
              command.account(),
              "ACCOUNT_IDENTITY_ERASED",
              "ACCOUNT",
              command.account().value(),
              Map.of()));
      metrics.count(USE_CASE, "erased");
      LOG.info("event=identity_erased Identidad borrada en Clavaris");
      return;
    }
    metrics.count(
        USE_CASE, outcome == IdentityErasurePort.Outcome.REFUSED ? "refused" : "unavailable");
    LOG.warn(
        "event=identity_erasure_pending outcome={} Se reintentará el borrado en Clavaris", outcome);
    throw new IdentityErasurePendingException(outcome);
  }
}
