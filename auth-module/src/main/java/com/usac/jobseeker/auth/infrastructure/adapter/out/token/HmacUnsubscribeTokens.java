package com.usac.jobseeker.auth.infrastructure.adapter.out.token;

import com.usac.jobseeker.auth.application.support.UnsubscribeTokenPort;
import com.usac.jobseeker.auth.domain.model.NotificationCategory;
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
 * Fichas de baja `cuenta.CATEGORÍA.firma` con HMAC-SHA256 (ADR-0022, decisión 6). No caducan: una
 * baja debe funcionar siempre. La firma se compara en tiempo constante y toda ficha inválida
 * responde igual, sin decir si falló el formato, la cuenta o la firma.
 */
public class HmacUnsubscribeTokens implements UnsubscribeTokenPort {

  private static final String ALGORITHM = "HmacSHA256";
  private static final String SEPARATOR = ".";
  private static final int PARTS = 3;

  private final SecretKeySpec key;

  /**
   * @param secret la clave de firma; una clave vacía haría falsificable cualquier ficha
   */
  public HmacUnsubscribeTokens(String secret) {
    if (secret == null || secret.isBlank()) {
      throw new IllegalArgumentException("la clave de las fichas de baja no puede estar vacía");
    }
    this.key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), ALGORITHM);
  }

  @Override
  public String issue(AccountId account, NotificationCategory category) {
    String body = account.value() + SEPARATOR + category.name();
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
    // Se firma y compara antes de interpretar nada: una ficha ajena no llega a `valueOf`.
    if (!MessageDigest.isEqual(
        sign(body).getBytes(StandardCharsets.UTF_8), parts[2].getBytes(StandardCharsets.UTF_8))) {
      return Optional.empty();
    }
    try {
      return Optional.of(
          new Subject(
              new AccountId(UUID.fromString(parts[0])), NotificationCategory.valueOf(parts[1])));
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
          .encodeToString(mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
    } catch (GeneralSecurityException e) {
      // HmacSHA256 lo exige toda JVM: si falla, el entorno está roto y no hay ficha que valga.
      throw new IllegalStateException("HMAC-SHA256 no disponible", e);
    }
  }
}
