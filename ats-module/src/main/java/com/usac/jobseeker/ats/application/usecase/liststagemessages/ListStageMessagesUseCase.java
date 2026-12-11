package com.usac.jobseeker.ats.application.usecase.liststagemessages;

import com.usac.jobseeker.ats.domain.model.PipelineStage;
import java.util.Map;

public interface ListStageMessagesUseCase {

  /** Los mensajes de la vacante por columna; vacío si no hay ninguno. */
  Map<PipelineStage, String> execute(ListStageMessagesQuery query);
}
