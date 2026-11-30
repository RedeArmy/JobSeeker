package com.usac.jobseeker.job.application.support;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Optional;
import java.util.UUID;

/** Lo que `job` pregunta a `auth` sobre empresas y respaldos (ADR-0024; ARCH-04). */
public interface SuccessionPort {

  /** La empresa activa de la cuenta y su respaldo aceptado que hoy puede recibir. */
  Plan plan(AccountId account);

  boolean canReceive(AccountId backup, UUID companyId);

  Standing standing(AccountId account);

  /** Un aviso dentro de la aplicación (BR-ACCT-16), por su código. */
  void notify(AccountId account, String noticeType);

  record Plan(Optional<UUID> companyId, Optional<AccountId> backup) {}

  /** El estado de la cuenta que importa para decidir. */
  enum Standing {
    ACTIVE,
    PENDING_DELETION,
    GONE
  }
}
