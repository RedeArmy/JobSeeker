package com.usac.jobseeker.job.application.support;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.domain.model.SavedJobSearch;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Puerto de salida de las búsquedas guardadas (REQ-C-02). */
public interface SavedJobSearchStorePort {

  /** De la más reciente a la más antigua. */
  List<SavedJobSearch> findByAccount(AccountId account);

  /**
   * Guarda la búsqueda solo si la cuenta tiene menos de {@code max}, con un candado de la cuenta:
   * de dos altas simultáneas con una plaza libre, solo una entra. `false` si ya está en el tope.
   */
  boolean insertIfUnderLimit(SavedJobSearch search, int max);

  /** Solo la borra su dueña; `false` si no existe o es de otra cuenta. */
  boolean delete(UUID id, AccountId account);

  /**
   * Las más atrasadas primero: las que tocaba revisar antes de {@code cutoff} según su frecuencia.
   */
  List<SavedJobSearch> findDue(Instant now, int limit);

  void markChecked(UUID id, Instant now);

  /** Borra todas las de la cuenta (anonimización); devuelve cuántas. */
  int eraseOf(AccountId account);
}
