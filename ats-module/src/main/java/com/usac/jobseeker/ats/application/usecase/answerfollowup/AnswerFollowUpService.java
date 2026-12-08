package com.usac.jobseeker.ats.application.usecase.answerfollowup;

import com.usac.jobseeker.ats.application.support.ApplicationStorePort;
import com.usac.jobseeker.ats.application.support.FollowUpStorePort;
import com.usac.jobseeker.ats.application.support.RecontactNoticePort;
import com.usac.jobseeker.ats.domain.model.FollowUpRequest;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.domain.error.InvalidStateException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import java.time.Clock;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Solo el candidato de la
 * postulación; para cualquier otro la solicitud no existe. Se responde una vez y nunca cambia la
 * postulación ni su elegibilidad (BR-FUP-05); quien la pidió recibe un aviso.
 */
public class AnswerFollowUpService implements AnswerFollowUpUseCase {

  /** El aviso que `auth` guarda y envía al reclutador (categoría `APPLICATIONS`). */
  public static final String NOTICE_TYPE = "FOLLOW_UP_ANSWERED";

  private static final String USE_CASE = "answer_follow_up";

  private final FollowUpStorePort store;
  private final ApplicationStorePort applications;
  private final RecontactNoticePort notices;
  private final UseCaseMetricsPort metrics;
  private final Clock clock;

  public AnswerFollowUpService(
      FollowUpStorePort store,
      ApplicationStorePort applications,
      RecontactNoticePort notices,
      UseCaseMetricsPort metrics,
      Clock clock) {
    this.store = Objects.requireNonNull(store, "store");
    this.applications = Objects.requireNonNull(applications, "applications");
    this.notices = Objects.requireNonNull(notices, "notices");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  @Transactional
  public void execute(AnswerFollowUpCommand command) {
    FollowUpRequest request =
        store
            .findById(command.followUpId())
            .filter(
                r ->
                    applications
                        .findById(r.application())
                        .filter(a -> a.candidateAccountId().equals(command.candidate()))
                        .isPresent())
            .orElseThrow(() -> failed("not_found", new NotFoundException()));
    if (request.status() != FollowUpRequest.Status.PENDING) {
      throw failed("already", new InvalidStateException());
    }
    FollowUpRequest answered = request.answer(command.answers(), clock.instant());
    if (!store.saveAnswersIfPending(answered)) {
      throw failed("already", new InvalidStateException());
    }
    notices.notify(request.requestedBy(), NOTICE_TYPE);
    metrics.count(USE_CASE, "answered");
  }

  private <E extends RuntimeException> E failed(String outcome, E error) {
    metrics.count(USE_CASE, outcome);
    return error;
  }
}
