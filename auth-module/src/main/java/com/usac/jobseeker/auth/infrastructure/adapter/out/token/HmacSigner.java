package com.usac.jobseeker.auth.infrastructure.adapter.out.token;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Objects;
import java.util.Optional;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Firma y verifica fichas `a.b.firma` con HMAC-SHA256. Lo comparten las fichas de baja de correos y
 * las de verificación del reclutador para que la parte delicada (firmar, comparar en tiempo
 * constante y no interpretar nada antes de verificar) exista una sola vez. El prefijo de dominio
 * separa los usos que comparten clave: una ficha de un uso jamás vale para otro.
 */
final class HmacSigner {

  private static final String ALGORITHM = "HmacSHA256";
  private static final String SEPARATOR = ".";
  private static final int PARTS = 3;

  private final SecretKeySpec key;
  private final String domain;

  /**
   * @param secret la clave de firma; una clave vacía haría falsificable cualquier ficha
   * @param domain prefijo que entra en la firma pero no en la ficha; vacío conserva las fichas ya
   *     emitidas
   * @param emptySecretMessage el mensaje de error cuando la clave está vacía
   */
  HmacSigner(String secret, String domain, String emptySecretMessage) {
    if (secret == null || secret.isBlank()) {
      throw new IllegalArgumentException(emptySecretMessage);
    }
    this.key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), ALGORITHM);
    this.domain = Objects.requireNonNull(domain, "domain");
  }

  /** La ficha `primera.segunda.firma`. */
  String issue(String first, String second) {
    String body = first + SEPARATOR + second;
    return body + SEPARATOR + sign(body);
  }

  /**
   * Las dos primeras partes de la ficha, solo si la firma es válida. Se firma y compara antes de
   * interpretar nada: una ficha ajena no llega a quien convierte las partes.
   */
  Optional<String[]> verified(String token) {
    if (token == null) {
      return Optional.empty();
    }
    String[] parts = token.split("\\.", -1);
    if (parts.length != PARTS) {
      return Optional.empty();
    }
    String body = parts[0] + SEPARATOR + parts[1];
    boolean valid =
        MessageDigest.isEqual(
            sign(body).getBytes(StandardCharsets.UTF_8), parts[2].getBytes(StandardCharsets.UTF_8));
    return valid ? Optional.of(new String[] {parts[0], parts[1]}) : Optional.empty();
  }

  private String sign(String body) {
    try {
      Mac mac = Mac.getInstance(ALGORITHM);
      mac.init(Objects.requireNonNull(key));
      return Base64.getUrlEncoder()
          .withoutPadding()
          .encodeToString(mac.doFinal((domain + body).getBytes(StandardCharsets.UTF_8)));
    } catch (GeneralSecurityException e) {
      // HmacSHA256 lo exige toda JVM: si falla, el entorno está roto y no hay ficha que valga.
      throw new IllegalStateException("HMAC-SHA256 no disponible", e);
    }
  }
}
