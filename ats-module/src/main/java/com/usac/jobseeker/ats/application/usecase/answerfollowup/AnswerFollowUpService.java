package com.usac.jobseeker.ats.application.usecase.answerfollowup;

import com.usac.jobseeker.ats.application.support.AnswerFileBinding;
import com.usac.jobseeker.ats.application.support.AnswerFileStorePort;
import com.usac.jobseeker.ats.application.support.ApplicationStorePort;
import com.usac.jobseeker.ats.application.support.FollowUpStorePort;
import com.usac.jobseeker.ats.application.support.RecontactNoticePort;
import com.usac.jobseeker.ats.domain.model.FollowUpItem;
import com.usac.jobseeker.ats.domain.model.FollowUpRequest;
import com.usac.jobseeker.ats.domain.model.QuestionType;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.domain.error.InvalidStateException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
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
  private final AnswerFileStorePort files;
  private final ApplicationStorePort applications;
  private final RecontactNoticePort notices;
  private final UseCaseMetricsPort metrics;
  private final Clock clock;

  public AnswerFollowUpService(
      FollowUpStorePort store,
      AnswerFileStorePort files,
      ApplicationStorePort applications,
      RecontactNoticePort notices,
      UseCaseMetricsPort metrics,
      Clock clock) {
    this.store = Objects.requireNonNull(store, "store");
    this.files = Objects.requireNonNull(files, "files");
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
    List<AnswerFileBinding.Use> uses = fileUses(answered);
    AnswerFileBinding.verify(files, command.candidate(), uses);
    if (!store.saveAnswersIfPending(answered)) {
      throw failed("already", new InvalidStateException());
    }
    // BR-APPQ-01: el archivo queda de la postulación del follow-up; la sentencia condicional
    // detecta que otra respuesta lo usó entretanto y deshace todo.
    AnswerFileBinding.attach(
        files, command.candidate(), request.application(), uses, clock.instant());
    notices.notify(request.requestedBy(), NOTICE_TYPE);
    metrics.count(USE_CASE, "answered");
  }

  private static List<AnswerFileBinding.Use> fileUses(FollowUpRequest answered) {
    List<AnswerFileBinding.Use> uses = new ArrayList<>();
    for (int i = 0; i < answered.items().size(); i++) {
      FollowUpItem item = answered.items().get(i);
      if (item.type() == QuestionType.FILE_UPLOAD && !item.answer().isEmpty()) {
        uses.add(
            new AnswerFileBinding.Use("answers[" + i + "]", UUID.fromString(item.answer().get(0))));
      }
    }
    return uses;
  }

  private <E extends RuntimeException> E failed(String outcome, E error) {
    metrics.count(USE_CASE, outcome);
    return error;
  }
}
