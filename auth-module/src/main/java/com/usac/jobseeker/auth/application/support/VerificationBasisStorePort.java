package com.usac.jobseeker.auth.application.support;

import com.usac.jobseeker.auth.domain.model.VerificationBasis;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;

/** Puerto de salida de `recruiter_verifications`: por qué una cuenta está verificada. */
public interface VerificationBasisStorePort {

  Optional<VerificationBasis> find(AccountId account);

  /** Varias cuentas con una consulta; las que no tienen fila no aparecen. */
  Map<AccountId, VerificationBasis> findAll(Collection<AccountId> accounts);

  /** Crea o reemplaza la base de la cuenta. */
  void upsert(VerificationBasis basis);

  /**
   * Quita la base de una cuenta que deja de estar verificada y revoca los avales que **recibió**:
   * ya no hay verificación que respaldar y su avalista recupera el cupo.
   */
  void remove(AccountId account, Instant now);

  /** Deja la verificación de la cuenta para que un operador la revise (D78). */
  void markNeedsReview(AccountId account);

  /**
   * Revoca los avales que dio una cuenta que perdió la verificación y marca a los avalados para
   * revisión; siguen verificados hasta que un operador decida (D78). Devuelve cuántos.
   */
  int revokeEndorsementsGivenBy(AccountId endorser, Instant now);
}
