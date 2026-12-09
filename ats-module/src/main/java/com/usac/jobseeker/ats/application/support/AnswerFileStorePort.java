package com.usac.jobseeker.ats.application.support;

import com.usac.jobseeker.ats.domain.model.AnswerFile;
import com.usac.jobseeker.ats.domain.model.ApplicationId;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Los archivos que se suben para responder preguntas de archivo (data-model.md §4.18). */
public interface AnswerFileStorePort {

  void insert(AnswerFile file);

  /** Los subidos por esa cuenta y todavía sin usar: sirve de tope contra subidas sin fin. */
  long countUnattached(AccountId owner);

  Optional<AnswerFile> findById(UUID id);

  /** Para mostrar el nombre y el tamaño de lo respondido; los que no existan no salen. */
  List<AnswerFile> findAll(Collection<UUID> ids);

  /** De los dados, los que esa cuenta subió, no se han usado y siguen vigentes. */
  Set<UUID> usable(AccountId owner, Collection<UUID> ids);

  /**
   * Los vincula a la postulación solo si siguen sin usar y son de esa cuenta, en una sola
   * sentencia: si otra postulación se adelantó, devuelve menos de los pedidos.
   */
  int attach(AccountId owner, Collection<UUID> ids, ApplicationId application, Instant at);

  /**
   * BR-DATA-05: los marca borrados (también los sin usar) y devuelve sus claves de objeto para
   * pedir su borrado físico. Idempotente: una segunda llamada no devuelve nada.
   */
  List<String> eraseOf(AccountId owner);

  /** Quita las filas sin usar anteriores al límite y devuelve sus claves, hasta {@code limit}. */
  List<String> discardUnattachedBefore(Instant cutoff, int limit);

  /** De las claves dadas, las que alguna fila usa; una consulta para todas. */
  Set<String> referenced(Collection<String> keys);
}
