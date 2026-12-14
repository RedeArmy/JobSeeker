package com.usac.jobseeker.job.application.usecase.getpostingemployer;

import java.util.Optional;
import java.util.UUID;

/** Interna, para `ats`: la vacante es la de una postulación que ya autorizó. */
public interface GetPostingEmployerUseCase {

  Optional<PostingEmployer> execute(UUID jobPostingId);
}
