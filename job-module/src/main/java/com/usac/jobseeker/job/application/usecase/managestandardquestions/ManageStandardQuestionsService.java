package com.usac.jobseeker.job.application.usecase.managestandardquestions;

import com.usac.jobseeker.common.application.audit.AuditEntry;
import com.usac.jobseeker.common.application.audit.AuditPort;
import com.usac.jobseeker.common.application.features.FeatureFlags;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.application.security.OperatorPolicyPort;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.StaleStateException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.support.StandardQuestionsStorePort;
import com.usac.jobseeker.job.domain.model.StandardQuestion;
import com.usac.jobseeker.job.domain.model.StandardQuestionDraft;
import java.time.Clock;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cada cambio lleva *compare-and-set* por versión, para que dos operadores no se pisen, y queda en
 * la auditoría sin el texto de la pregunta (BR-DATA-01): basta con qué pregunta y quién.
 */
public class ManageStandardQuestionsService implements ManageStandardQuestionsUseCase {

  private static final String USE_CASE = "manage_standard_questions";
  private static final String TARGET = "STANDARD_QUESTION";

  private final StandardQuestionsStorePort store;
  private final Guards guards;
  private final AuditPort audit;
  private final UseCaseMetricsPort metrics;
  private final Clock clock;
  private final Supplier<UUID> ids;

  public ManageStandardQuestionsService(
      StandardQuestionsStorePort store,
      Guards guards,
      AuditPort audit,
      UseCaseMetricsPort metrics,
      Clock clock,
      Supplier<UUID> ids) {
    this.store = Objects.requireNonNull(store, "store");
    this.guards = Objects.requireNonNull(guards, "guards");
    this.audit = Objects.requireNonNull(audit, "audit");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.ids = Objects.requireNonNull(ids, "ids");
  }

  /** Quién puede escribir; agrupado para no pasar de siete parámetros. */
  public record Guards(OperatorPolicyPort operators, FeatureFlagsPort flags) {}

  @Override
  @Transactional(readOnly = true)
  public StandardQuestionBank list(AccountId operator) {
    requireOperator(operator);
    metrics.count(USE_CASE, "listed");
    return new StandardQuestionBank(
        store.findAll(), guards.flags().isEnabledFor(FeatureFlags.APPLICATION_QUESTIONS, operator));
  }

  @Override
  @Transactional
  public StandardQuestion create(CreateStandardQuestionCommand command) {
    requireWriter(command.operator());
    StandardQuestion.Content content = validated(command.question());
    UUID id = ids.get();
    // Una clave propia que nunca choca con la semilla, que usa nombres legibles.
    StandardQuestion created =
        new StandardQuestion(
            id, "operator-" + id, content, true, StandardQuestion.Source.OPERATOR, 0);
    store.create(created, clock.instant());
    audited(command.operator(), "STANDARD_QUESTION_CREATED", id);
    metrics.count(USE_CASE, "created");
    return created;
  }

  @Override
  @Transactional
  public StandardQuestion update(UpdateStandardQuestionCommand command) {
    requireWriter(command.operator());
    StandardQuestion current = current(command.id(), command.expectedVersion());
    StandardQuestion.Content content = validated(command.question());
    if (content.equals(current.content())) {
      metrics.count(USE_CASE, "unchanged");
      return current;
    }
    return written(command.operator(), current, content, current.active(), "UPDATED");
  }

  @Override
  @Transactional
  public StandardQuestion retire(StandardQuestionStatusCommand command) {
    return status(command, false, "RETIRED");
  }

  @Override
  @Transactional
  public StandardQuestion restore(StandardQuestionStatusCommand command) {
    return status(command, true, "RESTORED");
  }

  private StandardQuestion status(
      StandardQuestionStatusCommand command, boolean active, String change) {
    requireWriter(command.operator());
    StandardQuestion current = current(command.id(), command.expectedVersion());
    if (current.active() == active) {
      metrics.count(USE_CASE, "unchanged");
      return current;
    }
    return written(command.operator(), current, current.content(), active, change);
  }

  private StandardQuestion written(
      AccountId operator,
      StandardQuestion current,
      StandardQuestion.Content content,
      boolean active,
      String change) {
    if (!store.updateIfVersion(current.id(), current.version(), content, active, clock.instant())) {
      metrics.count(USE_CASE, "stale");
      throw new StaleStateException();
    }
    audited(operator, "STANDARD_QUESTION_" + change, current.id());
    metrics.count(USE_CASE, change.toLowerCase(Locale.ROOT));
    return new StandardQuestion(
        current.id(), current.key(), content, active, current.source(), current.version() + 1);
  }

  private StandardQuestion current(UUID id, long expectedVersion) {
    StandardQuestion current =
        store
            .find(id)
            .orElseThrow(
                () -> {
                  metrics.count(USE_CASE, "not_found");
                  return new NotFoundException();
                });
    if (current.version() != expectedVersion) {
      metrics.count(USE_CASE, "stale");
      throw new StaleStateException();
    }
    return current;
  }

  private StandardQuestion.Content validated(StandardQuestionDraft draft) {
    try {
      return StandardQuestion.Content.of(draft);
    } catch (ValidationFailedException e) {
      metrics.count(USE_CASE, "invalid");
      throw e;
    }
  }

  // Para quien no es operador la bolsa de los operadores no existe (BR-ACCT-11).
  private void requireOperator(AccountId account) {
    if (!guards.operators().isOperator(account)) {
      metrics.count(USE_CASE, "not_operator");
      throw new NotFoundException();
    }
  }

  // ADR-0033: mientras la función se valida, también los operadores la escriben solo con la
  // bandera.
  private void requireWriter(AccountId account) {
    requireOperator(account);
    if (!guards.flags().isEnabledFor(FeatureFlags.APPLICATION_QUESTIONS, account)) {
      metrics.count(USE_CASE, "disabled");
      throw new NotFoundException();
    }
  }

  private void audited(AccountId operator, String action, UUID id) {
    audit.append(new AuditEntry(operator, action, TARGET, id, Map.of()));
  }
}
