package com.usac.jobseeker.job.application.support;

import com.usac.jobseeker.job.domain.model.ApplicationQuestion;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import java.util.List;

/** Puerto de salida de las preguntas de postulación: hijas del agregado, se reemplazan con él. */
public interface ApplicationQuestionsStorePort {

  /** Las preguntas en el orden en que el reclutador las dejó; vacía si no hay. */
  List<ApplicationQuestion> findByPosting(JobPostingId id);

  /** Reemplaza el conjunto completo; el llamador ya avanzó la versión de la vacante. */
  void replace(JobPostingId id, List<ApplicationQuestion> questions);
}
