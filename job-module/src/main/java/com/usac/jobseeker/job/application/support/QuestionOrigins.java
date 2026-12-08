package com.usac.jobseeker.job.application.support;

import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.domain.model.ApplicationQuestion;
import com.usac.jobseeker.job.domain.model.QuestionOrigin;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Comprueba de dónde dice venir cada copia de una vacante (BR-APPQ-11). Una copia que la vacante ya
 * tenía se acepta tal cual, aunque su pregunta se haya retirado, borrado o ya no sea visible: el
 * conjunto se reenvía entero y no debe perderla. Una copia nueva tiene que venir de una pregunta
 * estándar que exista o de una guardada de la bolsa que hoy ve quien guarda (BR-APPQ-12).
 */
public class QuestionOrigins {

  private final StandardQuestionsStorePort standard;
  private final SavedQuestionsStorePort saved;
  private final SuccessionPort succession;

  public QuestionOrigins(
      StandardQuestionsStorePort standard,
      SavedQuestionsStorePort saved,
      SuccessionPort succession) {
    this.standard = Objects.requireNonNull(standard, "standard");
    this.saved = Objects.requireNonNull(saved, "saved");
    this.succession = Objects.requireNonNull(succession, "succession");
  }

  /** La bolsa de guardadas que ve hoy la cuenta: la de su empresa activa o la personal. */
  public SavedQuestionsStorePort.Bank bankOf(AccountId recruiter) {
    return new SavedQuestionsStorePort.Bank(
        succession.plan(recruiter).companyId().orElse(null), recruiter);
  }

  /** Las violaciones `questions[i].originId: UNKNOWN`; vacía si todas valen. */
  public List<FieldViolation> unknown(
      AccountId recruiter, List<ApplicationQuestion> wanted, List<ApplicationQuestion> stored) {
    Set<Key> kept =
        stored.stream()
            .filter(q -> q.origin() != null)
            .map(q -> new Key(q.origin(), q.originId()))
            .collect(Collectors.toSet());
    Set<UUID> standardIds = idsOf(wanted, kept, QuestionOrigin.STANDARD);
    Set<UUID> savedIds = idsOf(wanted, kept, QuestionOrigin.SAVED);
    Set<UUID> knownStandard = standardIds.isEmpty() ? Set.of() : standard.existing(standardIds);
    Set<UUID> knownSaved =
        savedIds.isEmpty() ? Set.of() : saved.inBank(bankOf(recruiter), savedIds);
    List<FieldViolation> violations = new ArrayList<>();
    for (int i = 0; i < wanted.size(); i++) {
      ApplicationQuestion q = wanted.get(i);
      if (q.origin() == null || kept.contains(new Key(q.origin(), q.originId()))) {
        continue;
      }
      Set<UUID> known = q.origin() == QuestionOrigin.STANDARD ? knownStandard : knownSaved;
      if (!known.contains(q.originId())) {
        violations.add(new FieldViolation("questions[" + i + "].originId", "UNKNOWN"));
      }
    }
    return violations;
  }

  private static Set<UUID> idsOf(
      List<ApplicationQuestion> wanted, Set<Key> kept, QuestionOrigin origin) {
    return wanted.stream()
        .filter(q -> q.origin() == origin && !kept.contains(new Key(origin, q.originId())))
        .map(ApplicationQuestion::originId)
        .collect(Collectors.toSet());
  }

  private record Key(QuestionOrigin origin, UUID id) {}
}
