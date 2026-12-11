package com.usac.jobseeker.cv.application.usecase.getrecruiterpresentation;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Optional;
import java.util.UUID;

/**
 * Arma los datos públicos de un reclutador (BR-ACCT-08). **No decide quién puede verlos**: eso es
 * de quien lo llama. Vacío si la cuenta no es reclutadora, no tiene perfil profesional o está
 * anonimizada (BR-DATA-05).
 */
public interface GetRecruiterPresentationUseCase {

  Optional<RecruiterPresentation> byAccount(AccountId account);

  /** Lo mismo, a partir del identificador público del perfil profesional. */
  Optional<RecruiterPresentation> byPublicId(UUID publicId);
}
