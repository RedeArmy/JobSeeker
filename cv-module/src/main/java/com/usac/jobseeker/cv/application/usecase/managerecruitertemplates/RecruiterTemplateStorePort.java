package com.usac.jobseeker.cv.application.usecase.managerecruitertemplates;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.domain.model.RecruiterTemplate;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Puerto de salida de `recruiter_templates` (data-model.md §4.9). Todo es por dueño (BR-CVGEN-01).
 */
public interface RecruiterTemplateStorePort {

  /** Las del reclutador, de la más antigua a la más reciente. */
  List<RecruiterTemplate> findByOwner(AccountId owner);

  Optional<RecruiterTemplate> findOwned(AccountId owner, UUID id);

  /** Crea la plantilla si el reclutador tiene menos de `limit`; `false` si ya está en el tope. */
  boolean insertIfUnderLimit(RecruiterTemplate template, int limit);

  /** *Compare-and-set* sobre la versión; `false` si otra edición se adelantó o no es suya. */
  boolean updateIfVersion(RecruiterTemplate template, long expectedVersion);

  /**
   * Pone o quita el logo (con tipo `null` para quitarlo) y sube la versión; `false` si no es suya.
   */
  boolean replaceLogo(AccountId owner, UUID id, byte[] logo, String logoType, Instant now);

  /** `false` si no existe o no es suya. */
  boolean delete(AccountId owner, UUID id);
}
