package com.usac.jobseeker.job.application.support;

import com.usac.jobseeker.job.domain.model.StandardQuestion;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** La bolsa de preguntas estándar (BR-APPQ-10; TDD de job §10.9). */
public interface StandardQuestionsStorePort {

  /** Las activas, por categoría y texto: lo que ve un reclutador. */
  List<StandardQuestion> findActive();

  /** Todas, también las retiradas: lo que ve un operador. */
  List<StandardQuestion> findAll();

  Optional<StandardQuestion> find(UUID id);

  /** De esos ids, los que existen, activos o retirados: una copia antigua sigue siendo válida. */
  Set<UUID> existing(Collection<UUID> ids);

  void create(StandardQuestion question, Instant now);

  /**
   * Cambia contenido y estado si la versión sigue siendo la esperada; devuelve si se escribió. La
   * versión sube en uno.
   */
  boolean updateIfVersion(
      UUID id, long expectedVersion, StandardQuestion.Content content, boolean active, Instant now);
}
