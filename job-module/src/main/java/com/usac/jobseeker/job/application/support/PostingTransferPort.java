package com.usac.jobseeker.job.application.support;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.domain.model.JobPosting;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * La empresa de cada vacante y su cambio de dueño (BR-JOB-24 y 25). Va aparte de {@link
 * JobPostingStorePort} porque el dueño no se escribe en ninguna edición: solo aquí.
 */
public interface PostingTransferPort {

  /** La empresa de la vacante; vacía si es personal. */
  java.util.Optional<UUID> companyOf(JobPostingId posting);

  /** Marca la vacante recién creada con la empresa de su dueño. */
  void tagCompany(JobPostingId posting, UUID companyId);

  /**
   * Pasa a `to` las vacantes `PUBLISHED` y `CLOSED` de `from` que son de la empresa, con una
   * versión nueva, y registra cada traspaso. Devuelve cuántas pasaron.
   */
  int transfer(AccountId from, AccountId to, UUID companyId, Reason reason, Instant now);

  /** Devuelve a `original` lo que se traspasó por su eliminación y no se revirtió aún. */
  int revertDeletionTransfers(AccountId original, Instant now);

  /** Las `PUBLISHED` de la cuenta que son de esa empresa, para cerrarlas sin respaldo. */
  List<JobPosting> findPublishedOfCompany(AccountId owner, UUID companyId);

  /** Las `PUBLISHED` y `CLOSED` de empresa, para encontrar las que quedaron sin gestor. */
  List<CompanyPosting> findCompanyProcesses(int limit);

  /**
   * Da un gestor nuevo a una vacante de empresa (BR-JOB-27), registrándolo; `false` si ya no era de
   * `from`.
   */
  boolean assign(JobPostingId posting, AccountId from, AccountId to, Instant now);

  /**
   * Las vacantes de empresa que la cuenta gestionó y ya no: las suyas de otra empresa que la
   * activa, y las que se traspasaron cuando salió o se asignaron a otro (BR-VIS-09).
   */
  List<UUID> findFormerProcesses(AccountId account, java.util.Optional<UUID> activeCompany);

  /** Una vacante con su empresa. */
  record CompanyPosting(JobPosting posting, UUID companyId) {}

  /** Por qué se traspasó. */
  enum Reason {
    DELETION,
    LEFT_COMPANY,
    ASSIGNED
  }
}
