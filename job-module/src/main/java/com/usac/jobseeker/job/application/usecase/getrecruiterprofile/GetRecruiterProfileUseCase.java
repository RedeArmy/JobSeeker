package com.usac.jobseeker.job.application.usecase.getrecruiterprofile;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.support.RecruiterCardPort;
import com.usac.jobseeker.job.application.support.RecruiterProfileView;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import java.util.UUID;

/**
 * El perfil público de un reclutador (BR-ACCT-08). Todo es `NotFoundException` cuando no se puede
 * ver, sin decir por qué: función apagada, sin vacante publicada, anonimizado o inexistente.
 */
public interface GetRecruiterProfileUseCase {

  /** Quién publicó una vacante que `viewer` puede ver (la tarjeta de la pantalla de la vacante). */
  RecruiterProfileView ofPosting(AccountId viewer, JobPostingId posting);

  /** El perfil completo por su identificador público. */
  RecruiterProfileView byPublicId(AccountId viewer, UUID publicId);

  /** La foto, con las mismas condiciones que el perfil. */
  RecruiterCardPort.Photo photo(AccountId viewer, UUID publicId);
}
