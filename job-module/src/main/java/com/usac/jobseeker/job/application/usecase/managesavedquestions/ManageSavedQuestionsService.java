package com.usac.jobseeker.job.application.usecase.managesavedquestions;

import com.usac.jobseeker.common.application.audit.AuditEntry;
import com.usac.jobseeker.common.application.audit.AuditPort;
import com.usac.jobseeker.common.application.features.FeatureFlags;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.StaleStateException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.support.JobChange;
import com.usac.jobseeker.job.application.support.QuestionOrigins;
import com.usac.jobseeker.job.application.support.SavedQuestionsStorePort;
import com.usac.jobseeker.job.domain.model.ApplicationQuestion;
import com.usac.jobseeker.job.domain.model.ApplicationQuestionDraft;
import com.usac.jobseeker.job.domain.model.ApplicationQuestions;
import com.usac.jobseeker.job.domain.model.SavedQuestion;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cada cambio lleva *compare-and-set* por versión, porque los miembros de una empresa comparten la
 * bolsa, y queda en la auditoría con quién lo hizo y de qué bolsa, sin el texto (BR-DATA-01). Una
 * pregunta de otra bolsa no existe para quien la pide (`404`).
 */
public class ManageSavedQuestionsService implements ManageSavedQuestionsUseCase {

  private static final String STALE = "stale";

  private static final String USE_CASE = "manage_saved_questions";
  private static final String TARGET = "SAVED_QUESTION";

  private final SavedQuestionsStorePort saved;
  private final QuestionOrigins origins;
  private final JobChange change;
  private final Effects effects;
  private final int limit;

  public ManageSavedQuestionsService(
      SavedQuestionsStorePort saved,
      QuestionOrigins origins,
      JobChange change,
      Effects effects,
      int limit) {
    this.saved = Objects.requireNonNull(saved, "saved");
    this.origins = Objects.requireNonNull(origins, "origins");
    this.change = Objects.requireNonNull(change, "change");
    this.effects = Objects.requireNonNull(effects, "effects");
    this.limit = limit;
  }

  /** Lo que acompaña a cada cambio; agrupado para no pasar de siete parámetros. */
  public record Effects(FeatureFlagsPort flags, AuditPort audit, Clock clock, Supplier<UUID> ids) {}

  @Override
  @Transactional
  public SavedQuestion save(SaveQuestionCommand command) {
    SavedQuestionsStorePort.Bank bank = requireWriter(command.recruiter());
    ApplicationQuestion question = validated(command.question());
    SavedQuestion created =
        new SavedQuestion(
            effects.ids().get(),
            Optional.ofNullable(bank.companyId()),
            command.recruiter(),
            question,
            0);
    if (!saved.createWithin(bank, created, limit, now())) {
      throw change.failed(
          USE_CASE,
          "full",
          new ValidationFailedException(List.of(new FieldViolation("question", "TOO_MANY"))));
    }
    audited(command.recruiter(), "SAVED_QUESTION_CREATED", created);
    change.done(USE_CASE, "saved");
    return created;
  }

  @Override
  @Transactional
  public SavedQuestion update(UpdateSavedQuestionCommand command) {
    SavedQuestionsStorePort.Bank bank = requireWriter(command.recruiter());
    SavedQuestion current = current(bank, command.id(), command.expectedVersion());
    ApplicationQuestion question = validated(command.question());
    if (question.equals(current.question())) {
      change.done(USE_CASE, "unchanged");
      return current;
    }
    if (!saved.updateIfVersion(current.id(), current.version(), question, now())) {
      throw change.failed(USE_CASE, STALE, new StaleStateException());
    }
    SavedQuestion updated =
        new SavedQuestion(
            current.id(), current.companyId(), current.owner(), question, current.version() + 1);
    audited(command.recruiter(), "SAVED_QUESTION_UPDATED", updated);
    change.done(USE_CASE, "updated");
    return updated;
  }

  @Override
  @Transactional
  public void remove(RemoveSavedQuestionCommand command) {
    SavedQuestionsStorePort.Bank bank = requireWriter(command.recruiter());
    SavedQuestion current = current(bank, command.id(), command.expectedVersion());
    // Las vacantes que la copiaron la conservan: la copia es suya (BR-APPQ-11).
    if (!saved.deleteIfVersion(current.id(), current.version())) {
      throw change.failed(USE_CASE, STALE, new StaleStateException());
    }
    audited(command.recruiter(), "SAVED_QUESTION_DELETED", current);
    change.done(USE_CASE, "removed");
  }

  // ADR-0033: mientras la función se valida, cambiar la bolsa no existe para quien no la tiene.
  private SavedQuestionsStorePort.Bank requireWriter(AccountId recruiter) {
    change.requireRecruiter(USE_CASE, recruiter);
    if (!effects.flags().isEnabledFor(FeatureFlags.APPLICATION_QUESTIONS, recruiter)) {
      throw change.failed(USE_CASE, "disabled", new NotFoundException());
    }
    return origins.bankOf(recruiter);
  }

  // Una pregunta de otra bolsa (otra empresa, la personal de otro, o la propia tras entrar en una
  // empresa) no existe para quien la pide.
  private SavedQuestion current(SavedQuestionsStorePort.Bank bank, UUID id, long expected) {
    SavedQuestion found =
        saved
            .find(id)
            .filter(q -> inBank(bank, q))
            .orElseThrow(() -> change.failed(USE_CASE, "not_found", new NotFoundException()));
    if (found.version() != expected) {
      throw change.failed(USE_CASE, STALE, new StaleStateException());
    }
    return found;
  }

  private static boolean inBank(SavedQuestionsStorePort.Bank bank, SavedQuestion q) {
    return bank.company()
        ? q.companyId().filter(bank.companyId()::equals).isPresent()
        : q.companyId().isEmpty() && q.owner().equals(bank.owner());
  }

  private ApplicationQuestion validated(ApplicationQuestionDraft draft) {
    return change.guarded(USE_CASE, () -> ApplicationQuestions.single(draft));
  }

  private Instant now() {
    return effects.clock().instant();
  }

  private void audited(AccountId recruiter, String action, SavedQuestion question) {
    effects
        .audit()
        .append(
            new AuditEntry(
                recruiter,
                action,
                TARGET,
                question.id(),
                Map.of("bank", question.companyId().isPresent() ? "COMPANY" : "PERSONAL")));
  }
}
