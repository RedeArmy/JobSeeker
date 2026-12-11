package com.usac.jobseeker.ats.application.usecase.managestagemessages;

import com.usac.jobseeker.ats.domain.model.PipelineStage;
import java.util.Map;

/** Gestiona el mensaje de una columna y devuelve todos los de la vacante. */
public interface ManageStageMessagesUseCase {

  Map<PipelineStage, String> execute(ManageStageMessagesCommand command);
}
