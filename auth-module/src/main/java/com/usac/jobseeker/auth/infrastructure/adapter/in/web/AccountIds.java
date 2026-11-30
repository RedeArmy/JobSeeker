package com.usac.jobseeker.auth.infrastructure.adapter.in.web;

import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.security.Principal;
import java.util.UUID;

/** Cómo las rutas de empresa leen quién llama y a quién se refieren. */
final class AccountIds {

  private AccountIds() {}

  // `sub` ya fue validado como UUID por el decodificador de la cadena.
  static AccountId caller(Principal principal) {
    return new AccountId(UUID.fromString(principal.getName()));
  }

  // Un identificador que no es un UUID no puede ser de una cuenta: se trata como inexistente.
  static AccountId target(String raw) {
    try {
      return new AccountId(UUID.fromString(raw));
    } catch (IllegalArgumentException _) {
      throw new NotFoundException();
    }
  }
}
