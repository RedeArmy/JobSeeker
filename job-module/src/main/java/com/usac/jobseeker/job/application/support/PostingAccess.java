package com.usac.jobseeker.job.application.support;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.domain.model.JobPosting;
import java.util.Objects;

/**
 * Quién gestiona una vacante (BR-JOB-01 y 26): su reclutador y, si es de una empresa, **solo
 * mientras siga siendo miembro activo de ella**. Los procesos son de la empresa: quien la deja deja
 * de verlos y de poder seguirlos en el mismo instante, sin esperar a ningún evento. Todo lo que
 * pregunta «¿es suya?» pasa por aquí, también `ats` y `matching` a través de `getownedjobstate`.
 */
public class PostingAccess {

  private final PostingTransferPort postings;
  private final SuccessionPort succession;

  public PostingAccess(PostingTransferPort postings, SuccessionPort succession) {
    this.postings = Objects.requireNonNull(postings, "postings");
    this.succession = Objects.requireNonNull(succession, "succession");
  }

  public boolean manages(AccountId account, JobPosting posting) {
    return posting.isOwnedBy(account)
        && postings
            .companyOf(posting.id())
            .map(
                company -> succession.plan(account).companyId().filter(company::equals).isPresent())
            // Sin empresa es personal: siempre de quien la creó.
            .orElse(true);
  }
}
