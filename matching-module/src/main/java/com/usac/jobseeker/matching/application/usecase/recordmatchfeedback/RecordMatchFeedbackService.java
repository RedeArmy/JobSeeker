package com.usac.jobseeker.matching.application.usecase.recordmatchfeedback;

import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.SuggestionsDeniedException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.RecruiterVerification;
import com.usac.jobseeker.matching.application.usecase.calculatecompatibilityscore.ScoreStorePort;
import com.usac.jobseeker.matching.application.usecase.resolvesuggestedcandidate.SuggestionLookupPort;
import com.usac.jobseeker.matching.application.usecase.suggestcandidatesforjob.RecruiterTrustPort;
import com.usac.jobseeker.matching.domain.model.CandidateProfileId;
import com.usac.jobseeker.matching.domain.model.JobPostingId;
import com.usac.jobseeker.matching.domain.model.MatchFeedback;
import com.usac.jobseeker.matching.domain.model.StoredScore;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Solo se valora un puntaje
 * que quien valora vio: el reclutador, un sugerido que se le mostró para esa vacante (con la misma
 * confianza que pide verlo, ADR-0029); el candidato, el suyo, que existe guardado si lo consultó
 * (ADR-0031). Lo demás responde `404`, sin confirmar nada.
 */
public class RecordMatchFeedbackService implements RecordMatchFeedbackUseCase {

  private static final String USE_CASE = "record_match_feedback";

  private final MatchFeedbackStorePort feedback;
  private final ScoreStorePort scores;
  private final Visibility visibility;
  private final UseCaseMetricsPort metrics;
  private final Clock clock;

  /** Lo que decide si el reclutador vio ese perfil. */
  public record Visibility(
      RecruiterTrustPort trust, SuggestionLookupPort lookup, Duration shownWithin) {

    public Visibility {
      Objects.requireNonNull(trust, "trust");
      Objects.requireNonNull(lookup, "lookup");
      Objects.requireNonNull(shownWithin, "shownWithin");
    }
  }

  public RecordMatchFeedbackService(
      MatchFeedbackStorePort feedback,
      ScoreStorePort scores,
      Visibility visibility,
      UseCaseMetricsPort metrics,
      Clock clock) {
    this.feedback = Objects.requireNonNull(feedback, "feedback");
    this.scores = Objects.requireNonNull(scores, "scores");
    this.visibility = Objects.requireNonNull(visibility, "visibility");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  @Transactional
  public void execute(RecordMatchFeedbackCommand command) {
    MatchFeedback.Verdict verdict = parse(command);
    MatchFeedback.Reason reason = reason(command, verdict);
    JobPostingId job = new JobPostingId(command.jobPostingId());
    CandidateProfileId profile =
        command.asRecruiter() ? shownToRecruiter(command, job) : ownProfile(command);
    StoredScore score = scores.findCurrent(profile, job).orElseThrow(() -> notFound("no_score"));
    feedback.save(
        new MatchFeedback(
            profile,
            job,
            command.asRecruiter() ? MatchFeedback.Role.RECRUITER : MatchFeedback.Role.CANDIDATE,
            command.rater(),
            verdict,
            reason,
            score.score().overall(),
            score.score().calibrated(),
            score.score().version().value(),
            clock.instant()));
    metrics.count(USE_CASE, verdict.name().toLowerCase(Locale.ROOT));
  }

  private CandidateProfileId shownToRecruiter(
      RecordMatchFeedbackCommand command, JobPostingId job) {
    RecruiterVerification verification =
        visibility
            .trust()
            .verificationOf(command.rater())
            .orElseThrow(
                () -> {
                  metrics.count(USE_CASE, "forbidden");
                  return new ForbiddenCapabilityException();
                });
    if (verification != RecruiterVerification.VERIFIED) {
      metrics.count(USE_CASE, "not_verified");
      throw new SuggestionsDeniedException(
          verification == RecruiterVerification.SUSPENDED
              ? SuggestionsDeniedException.Reason.SUSPENDED
              : SuggestionsDeniedException.Reason.NOT_VERIFIED);
    }
    CandidateProfileId profile = new CandidateProfileId(command.candidateProfileId());
    if (!visibility
        .lookup()
        .shownTo(command.rater(), job, profile, clock.instant().minus(visibility.shownWithin()))) {
      throw notFound("not_shown");
    }
    return profile;
  }

  private CandidateProfileId ownProfile(RecordMatchFeedbackCommand command) {
    return feedback.profileOf(command.rater()).orElseThrow(() -> notFound("no_profile"));
  }

  private NotFoundException notFound(String outcome) {
    metrics.count(USE_CASE, outcome);
    return new NotFoundException();
  }

  // Se validan los dos campos a la vez, para devolver todas las violaciones juntas.
  private MatchFeedback.Verdict parse(RecordMatchFeedbackCommand command) {
    List<FieldViolation> violations = new ArrayList<>();
    MatchFeedback.Verdict verdict = enumOf(MatchFeedback.Verdict.class, command.verdict());
    if (verdict == null) {
      violations.add(new FieldViolation("verdict", "UNKNOWN"));
    }
    if (command.reason() != null
        && !command.reason().isBlank()
        && enumOf(MatchFeedback.Reason.class, command.reason()) == null) {
      violations.add(new FieldViolation("reason", "UNKNOWN"));
    }
    if (!violations.isEmpty()) {
      metrics.count(USE_CASE, "invalid");
      throw new ValidationFailedException(violations);
    }
    return verdict;
  }

  private MatchFeedback.Reason reason(
      RecordMatchFeedbackCommand command, MatchFeedback.Verdict verdict) {
    MatchFeedback.Reason reason =
        command.reason() == null || command.reason().isBlank()
            ? null
            : enumOf(MatchFeedback.Reason.class, command.reason());
    if (verdict == MatchFeedback.Verdict.NOT_USEFUL && reason == null) {
      metrics.count(USE_CASE, "invalid");
      throw new ValidationFailedException(List.of(new FieldViolation("reason", "REQUIRED")));
    }
    return reason;
  }

  private static <E extends Enum<E>> E enumOf(Class<E> type, String value) {
    if (value == null) {
      return null;
    }
    for (E candidate : type.getEnumConstants()) {
      if (candidate.name().equals(value)) {
        return candidate;
      }
    }
    return null;
  }
}
