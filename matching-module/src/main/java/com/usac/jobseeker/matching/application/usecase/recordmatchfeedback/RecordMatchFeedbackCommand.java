package com.usac.jobseeker.matching.application.usecase.recordmatchfeedback;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;
import java.util.UUID;

/**
 * Valorar un puntaje (BR-MATCH-11). El reclutador señala a un sugerido por el identificador opaco
 * de su perfil; el candidato valora el suyo y no señala a nadie (`candidateProfileId` nulo). El
 * veredicto y el motivo llegan como texto y el caso de uso los valida.
 */
public record RecordMatchFeedbackCommand(
    AccountId rater,
    boolean asRecruiter,
    UUID jobPostingId,
    UUID candidateProfileId,
    String verdict,
    String reason) {

  public RecordMatchFeedbackCommand {
    Objects.requireNonNull(rater, "rater");
    Objects.requireNonNull(jobPostingId, "jobPostingId");
    if (asRecruiter) {
      Objects.requireNonNull(candidateProfileId, "candidateProfileId");
    }
  }
}
