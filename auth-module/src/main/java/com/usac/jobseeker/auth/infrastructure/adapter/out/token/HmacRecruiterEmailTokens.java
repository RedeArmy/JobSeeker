package com.usac.jobseeker.auth.infrastructure.adapter.out.token;

import com.usac.jobseeker.auth.application.support.RecruiterEmailTokenPort;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Fichas `desafío.cuenta.firma` con HMAC-SHA256. La firma lleva un prefijo propio, de modo que una
 * ficha de baja de correos (misma clave) jamás vale como una de verificación. Se compara en tiempo
 * constante y toda ficha inválida responde igual.
 */
public class HmacRecruiterEmailTokens implements RecruiterEmailTokenPort {

  private static final String ALGORITHM = "HmacSHA256";
  private static final String SEPARATOR = ".";
  private static final String DOMAIN = "recruiter-email-verification:";
  private static final int PARTS = 3;

  private final SecretKeySpec key;

  public HmacRecruiterEmailTokens(String secret) {
    if (secret == null || secret.isBlank()) {
      throw new IllegalArgumentException(
          "la clave de las fichas de verificación no puede estar vacía");
    }
    this.key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), ALGORITHM);
  }

  @Override
  public String issue(UUID challengeId, AccountId account) {
    String body = challengeId + SEPARATOR + account.value();
    return body + SEPARATOR + sign(body);
  }

  @Override
  public Optional<Subject> verify(String token) {
    if (token == null) {
      return Optional.empty();
    }
    String[] parts = token.split("\\.", -1);
    if (parts.length != PARTS) {
      return Optional.empty();
    }
    String body = parts[0] + SEPARATOR + parts[1];
    // Se firma y compara antes de interpretar nada: una ficha ajena no llega a `fromString`.
    if (!MessageDigest.isEqual(
        sign(body).getBytes(StandardCharsets.UTF_8), parts[2].getBytes(StandardCharsets.UTF_8))) {
      return Optional.empty();
    }
    try {
      return Optional.of(
          new Subject(UUID.fromString(parts[0]), new AccountId(UUID.fromString(parts[1]))));
    } catch (IllegalArgumentException _) {
      return Optional.empty();
    }
  }

  private String sign(String body) {
    try {
      Mac mac = Mac.getInstance(ALGORITHM);
      mac.init(Objects.requireNonNull(key));
      return Base64.getUrlEncoder()
          .withoutPadding()
          .encodeToString(mac.doFinal((DOMAIN + body).getBytes(StandardCharsets.UTF_8)));
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("HMAC-SHA256 no disponible", e);
    }
  }
}
