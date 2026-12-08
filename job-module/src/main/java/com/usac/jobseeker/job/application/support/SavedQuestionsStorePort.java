package com.usac.jobseeker.job.application.support;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.domain.model.ApplicationQuestion;
import com.usac.jobseeker.job.domain.model.SavedQuestion;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Las bolsas de preguntas guardadas, de empresa o personales (BR-APPQ-12; TDD de job §10.9). */
public interface SavedQuestionsStorePort {

  /**
   * Una bolsa: la de la empresa si la hay; si no, la personal de la cuenta.
   *
   * @param companyId la empresa activa de la cuenta, o nulo
   */
  record Bank(UUID companyId, AccountId owner) {

    public boolean company() {
      return companyId != null;
    }
  }

  /** Las de la bolsa, en el orden en que se guardaron. */
  List<SavedQuestion> findBank(Bank bank);

  Optional<SavedQuestion> find(UUID id);

  /** De esos ids, los que están hoy en la bolsa. */
  Set<UUID> inBank(Bank bank, Collection<UUID> ids);

  /**
   * Guarda si la bolsa tiene menos de `limit`; devuelve si se guardó. El límite es una defensa
   * contra el abuso: dos guardados a la vez pueden pasarlo por uno.
   */
  boolean createWithin(Bank bank, SavedQuestion question, int limit, Instant now);

  /** Cambia la pregunta si la versión sigue siendo la esperada; la versión sube en uno. */
  boolean updateIfVersion(UUID id, long expectedVersion, ApplicationQuestion question, Instant now);

  boolean deleteIfVersion(UUID id, long expectedVersion);

  /** Pasa a la empresa las personales de la cuenta; devuelve cuántas. Idempotente. */
  int moveToCompany(AccountId owner, UUID companyId);

  /** Borra las personales de la cuenta (al anonimizarla); devuelve cuántas. Idempotente. */
  int deletePersonal(AccountId owner);
}
