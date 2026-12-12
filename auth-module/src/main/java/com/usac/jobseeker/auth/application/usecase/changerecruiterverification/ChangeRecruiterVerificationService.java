package com.usac.jobseeker.auth.application.usecase.changerecruiterverification;

import com.usac.jobseeker.auth.application.support.VerificationBasisStorePort;
import com.usac.jobseeker.auth.domain.model.VerificationBasis;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.StaleStateException;
import com.usac.jobseeker.common.domain.model.RecruiterVerification;
import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config`, sin estereotipos aquí (ADR-0015, ARCH-02). El
 * cambio es condicional al valor que se leyó, así que dos operadores simultáneos no se pisan. Ni el
 * log ni la métrica llevan el identificador de la cuenta (BR-DATA-01): solo el valor nuevo.
 */
public class ChangeRecruiterVerificationService implements ChangeRecruiterVerificationUseCase {

  private static final Logger LOG =
      LoggerFactory.getLogger(ChangeRecruiterVerificationService.class);
  private static final String USE_CASE = "change_recruiter_verification";

  private final RecruiterVerificationStorePort accounts;
  private final VerificationBasisStorePort bases;
  private final UseCaseMetricsPort metrics;
  private final Clock clock;

  public ChangeRecruiterVerificationService(
      RecruiterVerificationStorePort accounts,
      VerificationBasisStorePort bases,
      UseCaseMetricsPort metrics,
      Clock clock) {
    this.accounts = Objects.requireNonNull(accounts, "accounts");
    this.bases = Objects.requireNonNull(bases, "bases");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  @Transactional
  public boolean execute(ChangeRecruiterVerificationCommand command) {
    RecruiterVerification current =
        accounts
            .findOfRecruiter(command.accountId())
            .orElseThrow(
                () -> {
                  metrics.count(USE_CASE, "not_found");
                  return new NotFoundException();
                });
    if (current == command.target()) {
      return refreshBasis(command);
    }
    if (!accounts.updateIfCurrent(command.accountId(), current, command.target())) {
      metrics.count(USE_CASE, "stale");
      throw new StaleStateException();
    }
    recordBasis(command);
    String outcome = command.target().name().toLowerCase(Locale.ROOT);
    metrics.count(USE_CASE, outcome);
    LOG.info(
        "event=recruiter_verification_changed outcome={} Verificación de reclutador cambiada",
        outcome);
    return true;
  }

  // La causa se guarda en la misma transacción que el estado. Verificar sin decir por qué es la
  // vía de operador de siempre; dejar de estar verificado quita la causa y, si la cuenta avalaba a
  // otras, las deja para revisión de un operador (D78), nunca las suspende sola.
  private void recordBasis(ChangeRecruiterVerificationCommand command) {
    Instant now = clock.instant();
    if (command.target() == RecruiterVerification.VERIFIED) {
      bases.upsert(
          command.basis() != null
              ? command.basis()
              : VerificationBasis.byOperator(command.accountId(), null, now));
      return;
    }
    bases.revokeEndorsementsGivenBy(command.accountId(), now);
    bases.remove(command.accountId(), now);
  }

  // Seguir verificada con otra causa (un operador confirma a quien quedó en revisión, o pasa a
  // alguien a independiente) cambia la causa y no el estado. Repetir la misma no cambia nada.
  private boolean refreshBasis(ChangeRecruiterVerificationCommand command) {
    if (command.target() == RecruiterVerification.VERIFIED && command.basis() != null) {
      Optional<VerificationBasis> existing = bases.find(command.accountId());
      if (existing.isEmpty() || !command.basis().sameCause(existing.get())) {
        bases.upsert(command.basis());
        metrics.count(USE_CASE, "basis_changed");
        return true;
      }
    }
    metrics.count(USE_CASE, "unchanged");
    return false;
  }
}
