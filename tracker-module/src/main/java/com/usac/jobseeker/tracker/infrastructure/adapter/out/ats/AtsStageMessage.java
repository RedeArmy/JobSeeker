package com.usac.jobseeker.tracker.infrastructure.adapter.out.ats;

import com.usac.jobseeker.ats.application.usecase.getstagemessage.GetStageMessageQuery;
import com.usac.jobseeker.ats.application.usecase.getstagemessage.GetStageMessageUseCase;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.tracker.application.support.StageMessagePort;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Lee el mensaje de la columna con el caso de uso público de `ats` (ARCH-04). */
@Component
public class AtsStageMessage implements StageMessagePort {

  private final GetStageMessageUseCase message;

  public AtsStageMessage(GetStageMessageUseCase message) {
    this.message = message;
  }

  @Override
  public Optional<String> of(AccountId candidate, UUID applicationId) {
    return message.execute(new GetStageMessageQuery(candidate, applicationId));
  }
}
