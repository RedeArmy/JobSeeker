package com.usac.jobseeker.ats.application.support;

import com.usac.jobseeker.ats.domain.model.ApplicationNote;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Puerto de salida de las notas internas (REQ-R-02). Solo las lee quien gestiona la vacante. */
public interface ApplicationNotesStorePort {

  /** Las notas de la postulación, de la más antigua a la más reciente. */
  List<ApplicationNote> findByApplication(UUID applicationId);

  void insert(ApplicationNote note);

  /** `false` si la nota no existe, no es de ese autor o ya fue vaciada por la anonimización. */
  boolean update(UUID noteId, AccountId author, String body, Instant now);

  /** `false` si la nota no existe o no es de ese autor. */
  boolean delete(UUID noteId, AccountId author);

  /** Vacía el texto de las notas de las postulaciones del candidato; devuelve cuántas. */
  int eraseNotesOf(AccountId candidate, Instant now);
}
