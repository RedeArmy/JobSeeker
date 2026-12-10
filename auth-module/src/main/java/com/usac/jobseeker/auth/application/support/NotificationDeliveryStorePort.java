package com.usac.jobseeker.auth.application.support;

import com.usac.jobseeker.auth.domain.model.DeliveryStatus;
import com.usac.jobseeker.auth.domain.model.NoticeType;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Puerto de salida del registro de entregas por correo (ADR-0022). No guarda dirección ni cuerpo.
 */
public interface NotificationDeliveryStorePort {

  /** El aviso y de quién es, o vacío si ya no existe (la cuenta se anonimizó, p. ej.). */
  Optional<NoticeToDeliver> findNotice(UUID noticeId);

  /**
   * Abre la entrega si no existía y devuelve su estado actual: una entrega ya `SENT` o `SKIPPED` se
   * reconoce aquí y no se repite (la bandeja entrega al menos una vez, ADR-0016).
   */
  DeliveryStatus begin(UUID noticeId, Instant now);

  void recordFailedAttempt(UUID noticeId, Instant now);

  /** Cierra la entrega; `reason` es un código en mayúsculas cuando es `SKIPPED`. */
  void finish(UUID noticeId, DeliveryStatus status, String reason, Instant now);

  /**
   * Borra hasta `limit` entregas cerradas (`SENT` o `SKIPPED`) cuya última actualización es
   * anterior a `cutoff`; las `PENDING` nunca se tocan (TD-080). Devuelve cuántas borró.
   */
  int purgeClosedBefore(Instant cutoff, int limit);

  /** Un aviso pendiente de entregar. */
  record NoticeToDeliver(UUID id, AccountId account, NoticeType type) {}
}
