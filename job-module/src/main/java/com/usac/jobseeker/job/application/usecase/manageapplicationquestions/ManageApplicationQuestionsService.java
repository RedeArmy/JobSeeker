package com.usac.jobseeker.job.application.usecase.manageapplicationquestions;

import com.usac.jobseeker.common.application.features.FeatureFlags;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.InvalidStateException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.job.application.support.ApplicationQuestionsStorePort;
import com.usac.jobseeker.job.application.support.ApplicationQuestionsView;
import com.usac.jobseeker.job.application.support.JobChange;
import com.usac.jobseeker.job.application.support.QuestionOrigins;
import com.usac.jobseeker.job.domain.model.ApplicationQuestion;
import com.usac.jobseeker.job.domain.model.ApplicationQuestions;
import com.usac.jobseeker.job.domain.model.JobPosting;
import java.time.Clock;
import java.util.List;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). La versión de la vacante se
 * avanza antes de escribir las preguntas, como con las reglas: si otra edición ya la avanzó, esta
 * falla sin tocar nada. No publica ningún evento: las preguntas nunca deciden nada (BR-APPQ-08) ni
 * tocan el score. Cambiarlas no es retroactivo (BR-APPQ-13): cada postulación guarda la pregunta
 * tal como se le hizo.
 */
public class ManageApplicationQuestionsService implements ManageApplicationQuestionsUseCase {

  private static final String USE_CASE = "manage_application_questions";

  private final ApplicationQuestionsStorePort questions;
  private final QuestionOrigins origins;
  private final JobChange change;
  private final FeatureFlagsPort flags;
  private final Clock clock;

  public ManageApplicationQuestionsService(
      ApplicationQuestionsStorePort questions,
      QuestionOrigins origins,
      JobChange change,
      FeatureFlagsPort flags,
      Clock clock) {
    this.questions = Objects.requireNonNull(questions, "questions");
    this.origins = Objects.requireNonNull(origins, "origins");
    this.change = Objects.requireNonNull(change, "change");
    this.flags = Objects.requireNonNull(flags, "flags");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  @Transactional
  public ApplicationQuestionsView execute(ManageApplicationQuestionsCommand command) {
    change.requireRecruiter(USE_CASE, command.owner());
    // ADR-0033: mientras la función se valida, configurar no existe para quien no la tiene.
    if (!flags.isEnabledFor(FeatureFlags.APPLICATION_QUESTIONS, command.owner())) {
      throw change.failed(USE_CASE, "disabled", new NotFoundException());
    }
    JobPosting current = change.requireOwned(USE_CASE, command.owner(), command.id());
    change.requireVersion(USE_CASE, current, command.expectedVersion());
    // BR-APPQ-01: se configuran en borrador, publicada o cerrada; una archivada ya no recibe a
    // nadie.
    if (!current.status().isEditable()) {
      throw change.failed(USE_CASE, "invalid_state", new InvalidStateException());
    }
    List<ApplicationQuestion> wanted =
        change.guarded(USE_CASE, () -> ApplicationQuestions.of(command.questions()));
    List<ApplicationQuestion> stored = questions.findByPosting(current.id());
    // BR-APPQ-11 y 12: cada copia nueva viene de una pregunta que existe y que quien guarda ve.
    List<FieldViolation> unknown = origins.unknown(command.owner(), wanted, stored);
    if (!unknown.isEmpty()) {
      throw change.failed(USE_CASE, "invalid", new ValidationFailedException(unknown));
    }
    if (wanted.equals(stored)) {
      change.done(USE_CASE, "unchanged");
      return new ApplicationQuestionsView(current, stored, true);
    }
    JobPosting touched = change.guarded(USE_CASE, () -> current.touched(clock.instant()));
    change.save(USE_CASE, touched, command.expectedVersion());
    questions.replace(touched.id(), wanted);
    change.done(USE_CASE, "replaced");
    return new ApplicationQuestionsView(touched, wanted, true);
  }
}
