package com.usac.jobseeker.ats.application.usecase.getapplication;

import com.usac.jobseeker.ats.application.support.ActorCapabilityPort;
import com.usac.jobseeker.ats.application.support.AnswerFileStorePort;
import com.usac.jobseeker.ats.application.support.AnswerFileViews;
import com.usac.jobseeker.ats.application.support.ApplicantProfilesPort;
import com.usac.jobseeker.ats.application.support.ApplicantScoresPort;
import com.usac.jobseeker.ats.application.support.ApplicationAnswersStorePort;
import com.usac.jobseeker.ats.application.support.ApplicationStorePort;
import com.usac.jobseeker.ats.application.support.OwnedJobPort;
import com.usac.jobseeker.ats.domain.model.Application;
import com.usac.jobseeker.ats.domain.model.ApplicationAnswer;
import com.usac.jobseeker.ats.domain.model.ApplicationId;
import com.usac.jobseeker.ats.domain.model.QuestionType;
import com.usac.jobseeker.ats.domain.model.StatusChange;
import com.usac.jobseeker.common.application.audit.AuditEntry;
import com.usac.jobseeker.common.application.audit.AuditPort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Se autoriza por la vacante
 * de la postulación **antes** de pedir nada a `cv`: el contacto de un candidato nunca sale para
 * quien no es el dueño (REQ-C-07, regla 1).
 */
public class GetApplicationService implements GetApplicationUseCase {

  private static final String USE_CASE = "get_application";

  private final ActorCapabilityPort capabilities;
  private final OwnedJobPort jobs;
  private final ApplicationStorePort store;
  private final ApplicantScoresPort scores;
  private final ApplicantProfilesPort profiles;
  private final ApplicationAnswersStorePort answers;
  private final AnswerFileStorePort files;
  private final UseCaseMetricsPort metrics;
  private final AuditPort audit;

  /** Lo que se lee de las respuestas: el formulario y los archivos con que se respondió. */
  public record Answers(ApplicationAnswersStorePort stored, AnswerFileStorePort files) {}

  /** Lo que se emite al ejecutar: la métrica y el registro de auditoría. */
  public record Observers(UseCaseMetricsPort metrics, AuditPort audit) {}

  public GetApplicationService(
      ActorCapabilityPort capabilities,
      OwnedJobPort jobs,
      ApplicationStorePort store,
      ApplicantScoresPort scores,
      ApplicantProfilesPort profiles,
      Answers answers,
      Observers observers) {
    this.capabilities = Objects.requireNonNull(capabilities, "capabilities");
    this.jobs = Objects.requireNonNull(jobs, "jobs");
    this.store = Objects.requireNonNull(store, "store");
    this.scores = Objects.requireNonNull(scores, "scores");
    this.profiles = Objects.requireNonNull(profiles, "profiles");
    Objects.requireNonNull(answers, "answers");
    Objects.requireNonNull(observers, "observers");
    this.answers = Objects.requireNonNull(answers.stored(), "answers.stored");
    this.files = Objects.requireNonNull(answers.files(), "answers.files");
    this.metrics = Objects.requireNonNull(observers.metrics(), "observers.metrics");
    this.audit = Objects.requireNonNull(observers.audit(), "observers.audit");
  }

  @Override
  // Escribe: ver los datos de un candidato queda registrado (REQ-P-04).
  @Transactional
  public ApplicationDetail execute(GetApplicationQuery query) {
    if (!capabilities.isRecruiter(query.recruiter())) {
      throw failed("forbidden", new ForbiddenCapabilityException());
    }
    ApplicationId id = new ApplicationId(query.applicationId());
    Application application =
        store
            .findById(id)
            // BR-ACCT-05: nunca la propia, aunque ahora le haya tocado la vacante como respaldo.
            .filter(a -> !a.candidateAccountId().equals(query.recruiter()))
            .filter(a -> jobs.jobStatus(query.recruiter(), a.jobPostingId()).isPresent())
            .orElseThrow(() -> failed("not_found", new NotFoundException()));
    ApplicantScoresPort.Score score =
        scores
            .of(application.jobPostingId(), List.of(application.candidateProfileId()))
            .getOrDefault(
                application.candidateProfileId(), ApplicantScoresPort.Score.notCalculatedYet());
    ApplicantProfilesPort.Profile candidate =
        profiles
            .of(List.of(application.candidateAccountId()))
            .get(application.candidateAccountId());
    List<StatusChange> history = store.historyOf(List.of(id)).getOrDefault(id, List.of());
    audit.append(
        new AuditEntry(
            query.recruiter(),
            "APPLICATION_VIEWED",
            "APPLICATION",
            query.applicationId(),
            Map.of()));
    metrics.count(USE_CASE, "found");
    return new ApplicationDetail(
        application.id().value(),
        application.jobPostingId(),
        candidate,
        application.status().name(),
        application.stage().name(),
        name(application.rejectionReason()),
        application.version(),
        application.appliedAt(),
        application.updatedAt(),
        score,
        history.stream().map(GetApplicationService::changeOf).toList(),
        // BR-APPQ-09: lo que respondió al postular, con su origen; nunca decide nada (BR-APPQ-08).
        answersOf(id));
  }

  // Las de archivo traen el nombre y el tamaño del archivo, nunca su clave (ADR-0021 §3).
  private List<ApplicationDetail.Answer> answersOf(ApplicationId id) {
    List<ApplicationAnswer> stored = answers.findByApplication(id);
    var shown =
        AnswerFileViews.lookup(
            files,
            stored.stream()
                .filter(a -> a.question().type() == QuestionType.FILE_UPLOAD)
                .map(ApplicationAnswer::value)
                .toList());
    return stored.stream()
        .map(a -> ApplicationDetail.Answer.of(a).withFile(AnswerFileViews.of(shown, a.value())))
        .toList();
  }

  private static ApplicationDetail.Change changeOf(StatusChange change) {
    return new ApplicationDetail.Change(
        name(change.fromStatus()),
        name(change.fromStage()),
        change.toStatus().name(),
        change.toStage().name(),
        change.initiator().name(),
        name(change.rejectionReason()),
        change.changedAt());
  }

  private static String name(Enum<?> value) {
    return value == null ? null : value.name();
  }

  private <E extends RuntimeException> E failed(String outcome, E error) {
    metrics.count(USE_CASE, outcome);
    return error;
  }
}
