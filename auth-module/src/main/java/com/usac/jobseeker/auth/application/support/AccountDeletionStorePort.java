package com.usac.jobseeker.auth.application.support;

import com.usac.jobseeker.auth.domain.model.DeletionStatus;
import com.usac.jobseeker.auth.domain.model.IdentityStatus;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Puerto de salida del ciclo de eliminación de la cuenta (tdd/account-lifecycle.md §4). Cada
 * transición es un *compare-and-set* sobre el estado: devuelve `false` si la cuenta ya no estaba
 * donde se esperaba, y quien llama decide qué significa (otra petición se adelantó, o alguien
 * canceló justo antes del lote).
 */
public interface AccountDeletionStorePort {

  /** `ACTIVE → PENDING_DELETION` con las dos fechas (BR-DATA-04). */
  boolean markPendingDeletion(AccountId account, Instant requestedAt, Instant scheduledAt);

  /** `PENDING_DELETION → ACTIVE` solo si el plazo aún no venció en `now`; limpia las fechas. */
  boolean cancelPendingDeletion(AccountId account, Instant now);

  /** Las cuentas pendientes cuyo plazo venció en `now`, las más antiguas primero. */
  List<AccountId> findExpiredDeletions(Instant now, int limit);

  /** `PENDING_DELETION → ANONYMIZED` solo si el plazo venció en `now` (BR-DATA-05). */
  boolean markAnonymized(AccountId account, Instant now);

  /**
   * Las cuentas anonimizadas cuya identidad aún no consta como borrada en Clavaris, las más
   * antiguas primero.
   */
  List<AccountId> findPendingErasures(int limit);

  /** Cuántas hay y desde cuándo espera la más antigua; para vigilarlas (ADR-0012). */
  PendingErasures pendingErasures();

  /**
   * @param oldestAnonymizedAt nulo si no hay ninguna pendiente
   */
  record PendingErasures(long count, Instant oldestAnonymizedAt) {}

  /** Lo que la cascada a Clavaris necesita saber de una cuenta. */
  Optional<ErasureState> erasureState(AccountId account);

  /** Registra el 2xx de Clavaris; solo la primera vez. */
  void markIdentityErased(AccountId account, Instant now);

  /**
   * El estado de la cuenta para la cascada (D4).
   *
   * @param identityErasedAt cuándo Clavaris confirmó el borrado; nulo si aún no
   */
  record ErasureState(
      DeletionStatus deletionStatus, IdentityStatus identityStatus, Instant identityErasedAt) {

    /**
     * Ya no hay nada que pedir: se registró un 2xx, o el webhook de Clavaris dijo que no existe.
     */
    public boolean identityGone() {
      return identityErasedAt != null || identityStatus == IdentityStatus.DELETED;
    }
  }
}
