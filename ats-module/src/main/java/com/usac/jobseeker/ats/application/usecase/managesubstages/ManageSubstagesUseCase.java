package com.usac.jobseeker.ats.application.usecase.managesubstages;

import com.usac.jobseeker.ats.domain.model.PipelineSubstage;
import java.util.List;

/** Gestiona los estados internos de una vacante propia y devuelve todos los de la vacante. */
public interface ManageSubstagesUseCase {

  List<PipelineSubstage> execute(ManageSubstagesCommand command);
}
