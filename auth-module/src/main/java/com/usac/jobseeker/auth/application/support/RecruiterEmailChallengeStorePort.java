package com.usac.jobseeker.auth.application.support;

import com.usac.jobseeker.auth.domain.model.RecruiterEmailChallenge;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Puerto de salida de `recruiter_email_challenges`. */
public interface RecruiterEmailChallengeStorePort {

  Optional<RecruiterEmailChallenge> findById(UUID id);

  /** Marca como reemplazado el desafío vigente de la cuenta (si lo hay) y crea el nuevo. */
  void replacePending(RecruiterEmailChallenge challenge, Instant now);

  /** Cuántos desafíos creó la cuenta desde `since`, de cualquier estado. */
  long countCreatedSince(AccountId account, Instant since);

  /**
   * Registra el envío y **borra la dirección**; `false` si ya no estaba pendiente o ya se envió.
   */
  boolean markSent(UUID id, Instant now);

  /** `PENDING → CONFIRMED` y borra la dirección; `false` si otro lo cambió antes. */
  boolean markConfirmed(UUID id);

  /** Vence los pendientes cuya fecha pasó, borrando su dirección; devuelve cuántos. */
  int expireDue(Instant now, int limit);
}
