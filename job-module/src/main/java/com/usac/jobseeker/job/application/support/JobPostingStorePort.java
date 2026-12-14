package com.usac.jobseeker.job.application.support;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.domain.model.CandidateFacts;
import com.usac.jobseeker.job.domain.model.JobPosting;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Puerto de salida de la vacante. Las consultas por defecto **excluyen** las eliminadas
 * (BR-JOB-09): la fila se conserva por integridad referencial, pero ya no existe para nadie.
 */
public interface JobPostingStorePort {

  /** La vacante, o vacío si no existe o está eliminada. */
  Optional<JobPosting> findById(JobPostingId id);

  /**
   * Las vacantes vivas de entre las pedidas, en una consulta (coding-standards §8.1). Por defecto
   * pregunta de a una; el adaptador real lo sustituye.
   */
  default List<JobPosting> findAllByIds(Collection<JobPostingId> ids) {
    return ids.stream().map(this::findById).flatMap(Optional::stream).toList();
  }

  void insert(JobPosting posting);

  /**
   * Cuántas vacantes `PUBLISHED` tiene la cuenta, tras tomar un candado de transacción propio de
   * esa cuenta: quien publica cuenta y escribe sin que otra publicación de la misma cuenta se cuele
   * en medio (REQ-R-10). El candado se libera al terminar la transacción.
   */
  long lockAndCountPublished(AccountId owner);

  /**
   * Escribe la vacante completa con su versión nueva solo si la guardada es `expectedVersion`: el
   * *compare-and-set* de toda edición y transición. `false` si otra se adelantó.
   */
  boolean updateIfVersion(JobPosting posting, long expectedVersion);

  /**
   * Las vacantes pedidas **incluidas las eliminadas**, en una consulta. Solo para quien debe seguir
   * mostrando una vacante borrada, como el tracker del candidato (BR-JOB-09); el resto del sistema
   * usa las lecturas que las excluyen.
   */
  List<JobPosting> findAllByIdsIncludingDeleted(Collection<JobPostingId> ids);

  /**
   * Una página de las vacantes que la cuenta gestiona, salvo las eliminadas, de la más nueva a la
   * más vieja: las personales y las de `activeCompany` (BR-JOB-26).
   */
  List<JobPosting> findOwned(
      AccountId owner, Optional<java.util.UUID> activeCompany, long offset, int limit);

  long countOwned(AccountId owner, Optional<java.util.UUID> activeCompany);

  /**
   * Una página del listado general (BR-JOB-11): solo `PUBLISHED` y `CLOSED`, las publicadas primero
   * y cada grupo de la publicación más reciente a la más vieja, sin las propias de `viewer` ni las
   * que una regla le oculta según `facts`, salvo invitación (BR-ELIG-04, BR-VIS-08), ni las de
   * quien figura en `hidden` (ADR-0035).
   */
  List<JobPosting> findVisibleToCandidates(
      AccountId viewer, CandidateFacts facts, HiddenPostings hidden, long offset, int limit);

  long countVisibleToCandidates(AccountId viewer, CandidateFacts facts, HiddenPostings hidden);

  /** Si esa vacante es de una cuenta o empresa de `hidden`. */
  boolean isHidden(JobPostingId posting, HiddenPostings hidden);

  /**
   * Hasta `limit` vacantes `CLOSED` cerradas en `cutoff` o antes, las más antiguas primero: las que
   * ya cumplieron su plazo de archivado (BR-JOB-06).
   */
  List<JobPosting> findClosedUntil(java.time.Instant cutoff, int limit);

  /** Las vacantes `PUBLISHED` de la cuenta, para cerrarlas cuando se anonimiza (BR-JOB-23). */
  List<JobPosting> findPublishedOwnedBy(AccountId owner);

  /**
   * Si la cuenta tiene al menos una vacante publicada: lo que hace público su perfil (BR-ACCT-08).
   */
  boolean hasPublished(AccountId owner);
}
