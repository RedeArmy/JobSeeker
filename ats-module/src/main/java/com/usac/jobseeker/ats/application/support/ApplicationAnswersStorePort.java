package com.usac.jobseeker.ats.application.support;

import com.usac.jobseeker.ats.domain.model.ApplicationAnswer;
import com.usac.jobseeker.ats.domain.model.ApplicationId;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.List;

/** Las respuestas del formulario de cada postulación (data-model.md §4.16). */
public interface ApplicationAnswersStorePort {

  /** En la misma transacción que la postulación: no hay postulación con medio formulario. */
  void insertAll(ApplicationId application, List<ApplicationAnswer> answers);

  /** En el orden del formulario. */
  List<ApplicationAnswer> findByApplication(ApplicationId application);

  /**
   * BR-DATA-05: vacía las respuestas de un candidato anonimizado y conserva la pregunta, el origen
   * y la fecha, para que el reclutador siga viendo qué preguntó. Las de archivo conservan el
   * identificador (no es un dato personal): el archivo en sí se borra aparte y la vista dice
   * «archivo eliminado por el titular».
   *
   * @return cuántas respuestas se vaciaron
   */
  int eraseAnswersOf(AccountId candidate);
}
