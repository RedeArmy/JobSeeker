package com.usac.jobseeker.ats.application.usecase.getstagemessage;

import com.usac.jobseeker.ats.application.support.ApplicationStorePort;
import com.usac.jobseeker.ats.application.support.StageMessageStorePort;
import com.usac.jobseeker.ats.domain.model.ApplicationId;
import com.usac.jobseeker.ats.domain.model.ApplicationStatus;
import java.util.Objects;
import java.util.Optional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Lee por la postulación y
 * con el dueño comprobado: la de otro candidato es indistinguible de una inexistente. Solo una en
 * proceso muestra mensaje: tras contratar, descartar o retirarse ya no hay una columna que
 * explicar.
 */
public class GetStageMessageService implements GetStageMessageUseCase {

  private final ApplicationStorePort applications;
  private final StageMessageStorePort messages;

  public GetStageMessageService(ApplicationStorePort applications, StageMessageStorePort messages) {
    this.applications = Objects.requireNonNull(applications, "applications");
    this.messages = Objects.requireNonNull(messages, "messages");
  }

  @Override
  public Optional<String> execute(GetStageMessageQuery query) {
    return applications
        .findById(new ApplicationId(query.applicationId()))
        .filter(a -> a.candidateAccountId().equals(query.candidate()))
        .filter(a -> a.status() == ApplicationStatus.ACTIVE)
        .flatMap(a -> messages.find(a.jobPostingId(), a.stage()));
  }
}
