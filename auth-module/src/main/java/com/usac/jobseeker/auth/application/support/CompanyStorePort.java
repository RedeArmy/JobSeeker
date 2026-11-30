package com.usac.jobseeker.auth.application.support;

import com.usac.jobseeker.auth.domain.model.CompanyMembership;
import com.usac.jobseeker.auth.domain.model.RecruiterBackup;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Puerto de salida de empresas, pertenencias y respaldos (tdd/company-backup.md §1). */
public interface CompanyStorePort {

  Optional<CompanyMembership> liveMembership(AccountId account);

  /** Una solicitud `PENDING`; `false` si la cuenta ya tiene una viva. */
  boolean requestMembership(AccountId account, String companyName, Instant now);

  /** Las solicitudes pendientes, las más antiguas primero. */
  List<CompanyMembership> pendingRequests(int limit);

  /**
   * Aprueba la solicitud pendiente, encontrando o creando la empresa por su nombre; vacío si no
   * había solicitud pendiente.
   */
  Optional<CompanyMembership> approve(AccountId account, Instant now);

  boolean reject(AccountId account, Instant now);

  /** Termina la solicitud o pertenencia viva. */
  boolean end(AccountId account, Instant now);

  List<AccountId> activeMembers(UUID companyId);

  Optional<RecruiterBackup> backupOf(AccountId owner);

  /** Las configuraciones en que `backup` es el respaldo. */
  List<RecruiterBackup> backing(AccountId backup);

  /** Sustituye la configuración del titular por una `PENDING`. */
  void saveBackup(AccountId owner, AccountId backup, UUID companyId, Instant now);

  /** `PENDING → ACCEPTED` solo si ese respaldo es el designado. */
  boolean acceptBackup(AccountId owner, AccountId backup, Instant now);

  boolean removeBackup(AccountId owner);
}
