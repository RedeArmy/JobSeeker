package com.usac.jobseeker.app.infrastructure.security;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Base de las pruebas que encienden el límite de tasa (ADR-0011), un solo contexto para todas
 * (TD-017). Cada política que alguna agota tiene aquí una ráfaga corta, todas a la vez: los cubos
 * son por cuenta o por dirección, así que cada prueba usa sus propias cuentas y direcciones IP y no
 * gasta los de otra. Las políticas que nadie agota conservan sus valores de producción.
 */
public abstract class RateLimitedIntegrationTest extends SharedIssuerIntegrationTest {

  /** Lecturas y escrituras por cuenta antes del 429. */
  protected static final int READ_CAPACITY = 3;

  protected static final int WRITE_CAPACITY = 3;

  /** Entregas por dirección al receptor de webhooks, e inicios de sesión por dirección. */
  protected static final int WEBHOOK_BURST = 3;

  protected static final int LOGIN_CAPACITY = 2;

  /**
   * El receptor necesita un secreto para aceptar algo y poder agotar su cubo con entregas válidas.
   */
  protected static final String WEBHOOK_SECRET = "whsec-limite";

  @DynamicPropertySource
  static void rateLimitProperties(DynamicPropertyRegistry registry) {
    registry.add("jobseeker.ratelimit.enabled", () -> "true");
    registry.add("jobseeker.ratelimit.policies.read.capacity", () -> READ_CAPACITY);
    registry.add("jobseeker.ratelimit.policies.read.refill-tokens", () -> READ_CAPACITY);
    registry.add("jobseeker.ratelimit.policies.write.capacity", () -> WRITE_CAPACITY);
    registry.add("jobseeker.ratelimit.policies.write.refill-tokens", () -> WRITE_CAPACITY);
    registry.add("jobseeker.ratelimit.policies.webhook.capacity", () -> WEBHOOK_BURST);
    registry.add("jobseeker.ratelimit.policies.webhook.refill-tokens", () -> WEBHOOK_BURST);
    registry.add("jobseeker.ratelimit.policies.login.capacity", () -> LOGIN_CAPACITY);
    registry.add("jobseeker.ratelimit.policies.login.refill-tokens", () -> LOGIN_CAPACITY);
    registry.add("jobseeker.auth.webhook.secret", () -> WEBHOOK_SECRET);
  }
}
