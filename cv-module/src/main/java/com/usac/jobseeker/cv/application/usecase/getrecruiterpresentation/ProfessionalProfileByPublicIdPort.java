package com.usac.jobseeker.cv.application.usecase.getrecruiterpresentation;

import com.usac.jobseeker.cv.domain.model.ProfessionalProfile;
import com.usac.jobseeker.cv.domain.model.ProfessionalProfileId;
import java.util.Optional;

/**
 * Puerto de salida: el perfil profesional por el identificador que se expone hacia afuera (nunca la
 * cuenta). Una cuenta anonimizada se trata como ausente (BR-DATA-05).
 */
public interface ProfessionalProfileByPublicIdPort {

  Optional<ProfessionalProfile> findById(ProfessionalProfileId profileId);
}
