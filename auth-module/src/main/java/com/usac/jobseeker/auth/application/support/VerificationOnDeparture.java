package com.usac.jobseeker.auth.application.support;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.UUID;

/** Qué le pasa a la verificación de quien deja una empresa (ADR-0029 enmienda 1, regla 7). */
@FunctionalInterface
public interface VerificationOnDeparture {

  /** No hace nada: para quien arma una salida sin verificación nueva (una prueba). */
  VerificationOnDeparture NONE = (account, company, now) -> {};

  void apply(AccountId account, UUID company, Instant now);
}
