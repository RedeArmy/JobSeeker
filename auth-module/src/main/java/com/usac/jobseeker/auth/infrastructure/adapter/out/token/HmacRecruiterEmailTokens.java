package com.usac.jobseeker.auth.infrastructure.adapter.out.token;

import com.usac.jobseeker.auth.application.support.RecruiterEmailTokenPort;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Optional;
import java.util.UUID;

/**
 * Fichas `desafío.cuenta.firma` con HMAC-SHA256. La firma lleva un prefijo propio, de modo que una
 * ficha de baja de correos (misma clave) jamás vale como una de verificación. Se compara en tiempo
 * constante y toda ficha inválida responde igual.
 */
public class HmacRecruiterEmailTokens implements RecruiterEmailTokenPort {

  private final HmacSigner signer;

  public HmacRecruiterEmailTokens(String secret) {
    this.signer =
        new HmacSigner(
            secret,
            "recruiter-email-verification:",
            "la clave de las fichas de verificación no puede estar vacía");
  }

  @Override
  public String issue(UUID challengeId, AccountId account) {
    return signer.issue(challengeId.toString(), account.value().toString());
  }

  @Override
  public Optional<Subject> verify(String token) {
    return signer.verified(token).flatMap(HmacRecruiterEmailTokens::subject);
  }

  private static Optional<Subject> subject(String[] parts) {
    try {
      return Optional.of(
          new Subject(UUID.fromString(parts[0]), new AccountId(UUID.fromString(parts[1]))));
    } catch (IllegalArgumentException _) {
      return Optional.empty();
    }
  }
}
