package com.usac.jobseeker.cv.application.usecase.decideexperienceproposal;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.UUID;

/** La persona contesta las propuestas de su propio perfil (BR-DISC-13). */
public interface DecideExperienceProposalUseCase {

  ProposalsView pending(AccountId account);

  /** Añade la experiencia y cierra los puestos que la persona dijo haber terminado, todo o nada. */
  void confirm(ConfirmExperienceCommand command);

  void dismiss(AccountId account, UUID proposalId);
}
