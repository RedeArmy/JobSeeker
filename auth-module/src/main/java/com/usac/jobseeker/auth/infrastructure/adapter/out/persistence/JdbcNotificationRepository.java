package com.usac.jobseeker.auth.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.auth.application.support.NotificationDeliveryStorePort;
import com.usac.jobseeker.auth.application.support.NotificationPreferencesStorePort;
import com.usac.jobseeker.auth.domain.model.DeliveryStatus;
import com.usac.jobseeker.auth.domain.model.NoticeType;
import com.usac.jobseeker.auth.domain.model.NotificationCategory;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Adaptador JDBC de `notification_deliveries` y `notification_preferences` (ADR-0032, ADR-0022). El
 * único canal es el correo, que va como constante y no como parámetro del puerto: un canal nuevo es
 * un cambio de puerto y de restricción, no un valor suelto.
 */
public class JdbcNotificationRepository
    implements NotificationDeliveryStorePort, NotificationPreferencesStorePort {

  private static final String NOTICE = "notice";
  private static final String CATEGORY = "category";
  private static final String ACCOUNT = "account";
  private static final String NOW = "now";

  private final JdbcClient jdbc;

  public JdbcNotificationRepository(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  // ---- entregas ----

  @Override
  public Optional<NoticeToDeliver> findNotice(UUID noticeId) {
    return jdbc.sql("select id, account_id, notice_type from account_notices where id = :notice")
        .param(NOTICE, noticeId)
        .query(
            (rows, n) ->
                new NoticeToDeliver(
                    rows.getObject("id", UUID.class),
                    new AccountId(rows.getObject("account_id", UUID.class)),
                    NoticeType.valueOf(rows.getString("notice_type"))))
        .optional();
  }

  // ON CONFLICT DO NOTHING y lectura aparte: dos entregas del mismo evento no abren dos filas y
  // ambas ven el estado que quedó.
  @Override
  public DeliveryStatus begin(UUID noticeId, Instant now) {
    jdbc.sql(
            "insert into notification_deliveries (notice_id, channel, status, attempts,"
                + " created_at, updated_at) values (:notice, 'EMAIL', 'PENDING', 0, :now, :now)"
                + " on conflict (notice_id, channel) do nothing")
        .param(NOTICE, noticeId)
        .param(NOW, utc(now))
        .update();
    return DeliveryStatus.valueOf(
        jdbc.sql(
                "select status from notification_deliveries"
                    + " where notice_id = :notice and channel = 'EMAIL'")
            .param(NOTICE, noticeId)
            .query(String.class)
            .single());
  }

  @Override
  public void recordFailedAttempt(UUID noticeId, Instant now) {
    jdbc.sql(
            "update notification_deliveries set attempts = attempts + 1, updated_at = :now"
                + " where notice_id = :notice and channel = 'EMAIL' and status = 'PENDING'")
        .param(NOTICE, noticeId)
        .param(NOW, utc(now))
        .update();
  }

  @Override
  public void finish(UUID noticeId, DeliveryStatus status, String reason, Instant now) {
    jdbc.sql(
            "update notification_deliveries set status = :status, reason = :reason,"
                + " attempts = attempts + 1, updated_at = :now"
                + " where notice_id = :notice and channel = 'EMAIL' and status = 'PENDING'")
        .param("status", status.name())
        .param("reason", reason)
        .param(NOTICE, noticeId)
        .param(NOW, utc(now))
        .update();
  }

  // Por tandas y por clave primaria: el `limit` acota cada confirmación. El índice parcial por
  // `updated_at` (solo cerradas) evita recorrer la tabla entera en cada pasada.
  @Override
  public int purgeClosedBefore(Instant cutoff, int limit) {
    return jdbc.sql(
            """
            delete from notification_deliveries
            where (notice_id, channel) in (
              select notice_id, channel from notification_deliveries
              where status <> 'PENDING' and updated_at < :cutoff
              limit :limit)
            """)
        .param("cutoff", utc(cutoff))
        .param("limit", limit)
        .update();
  }

  // ---- preferencias ----

  @Override
  public boolean isEnabled(AccountId account, NotificationCategory category) {
    return jdbc.sql(
            "select coalesce((select enabled from notification_preferences"
                + " where account_id = :account and category = :category), true)")
        .param(ACCOUNT, account.value())
        .param(CATEGORY, category.name())
        .query(Boolean.class)
        .single();
  }

  @Override
  public Map<NotificationCategory, Boolean> explicit(AccountId account) {
    Map<NotificationCategory, Boolean> result = new EnumMap<>(NotificationCategory.class);
    jdbc.sql("select category, enabled from notification_preferences where account_id = :account")
        .param(ACCOUNT, account.value())
        .query(
            (rows, n) ->
                result.put(
                    NotificationCategory.valueOf(rows.getString(CATEGORY)),
                    rows.getBoolean("enabled")))
        .list();
    return result;
  }

  // Un solo `upsert`: dos clics a la vez dejan el último, sin fila duplicada.
  @Override
  public void set(AccountId account, NotificationCategory category, boolean enabled, Instant now) {
    jdbc.sql(
            "insert into notification_preferences (account_id, category, enabled, updated_at)"
                + " values (:account, :category, :enabled, :now)"
                + " on conflict (account_id, category) do update set enabled = excluded.enabled,"
                + " updated_at = excluded.updated_at")
        .param(ACCOUNT, account.value())
        .param(CATEGORY, category.name())
        .param("enabled", enabled)
        .param(NOW, utc(now))
        .update();
  }

  private static OffsetDateTime utc(Instant instant) {
    return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
  }
}
