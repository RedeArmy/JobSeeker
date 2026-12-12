package com.usac.jobseeker.auth.application.support;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Optional;
import java.util.UUID;

/**
 * Las fichas del enlace de verificación del correo: identifican el desafío y a la cuenta y llevan
 * una firma. No hay nada que guardar: se recomputa, así que una filtración de la base no permite
 * confirmar un desafío.
 */
public interface RecruiterEmailTokenPort {

  String issue(UUID challengeId, AccountId account);

  /** Vacío si la ficha no es válida; no dice por qué falló. */
  Optional<Subject> verify(String token);

  record Subject(UUID challengeId, AccountId account) {}
}
