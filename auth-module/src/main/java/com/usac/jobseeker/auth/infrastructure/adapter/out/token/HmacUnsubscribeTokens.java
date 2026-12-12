package com.usac.jobseeker.auth.infrastructure.adapter.out.token;

import com.usac.jobseeker.auth.application.support.UnsubscribeTokenPort;
import com.usac.jobseeker.auth.domain.model.NotificationCategory;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Optional;
import java.util.UUID;

/**
 * Fichas de baja `cuenta.CATEGORÍA.firma` con HMAC-SHA256 (ADR-0022, decisión 6). No caducan: una
 * baja debe funcionar siempre. La firma se compara en tiempo constante y toda ficha inválida
 * responde igual, sin decir si falló el formato, la cuenta o la firma.
 */
public class HmacUnsubscribeTokens implements UnsubscribeTokenPort {

  private final HmacSigner signer;

  /**
   * @param secret la clave de firma; una clave vacía haría falsificable cualquier ficha
   */
  public HmacUnsubscribeTokens(String secret) {
    // Sin prefijo de dominio: así siguen valiendo las fichas de baja ya enviadas por correo.
    this.signer = new HmacSigner(secret, "", "la clave de las fichas de baja no puede estar vacía");
  }

  @Override
  public String issue(AccountId account, NotificationCategory category) {
    return signer.issue(account.value().toString(), category.name());
  }

  @Override
  public Optional<Subject> verify(String token) {
    return signer.verified(token).flatMap(HmacUnsubscribeTokens::subject);
  }

  private static Optional<Subject> subject(String[] parts) {
    try {
      return Optional.of(
          new Subject(
              new AccountId(UUID.fromString(parts[0])), NotificationCategory.valueOf(parts[1])));
    } catch (IllegalArgumentException _) {
      return Optional.empty();
    }
  }
}
