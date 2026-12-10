package com.usac.jobseeker.auth.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.auth.domain.model.DeliveryStatus;
import com.usac.jobseeker.auth.domain.model.NoticeType;
import com.usac.jobseeker.auth.domain.model.NotificationCategory;
import com.usac.jobseeker.auth.infrastructure.AuthPostgres;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Entregas y preferencias contra PostgreSQL 17 (ADR-0032, ADR-0022). */
class JdbcNotificationRepositoryTest {

  private static final Instant T0 = Instant.parse("2026-12-01T10:00:00Z");

  private final JdbcClient jdbc = JdbcClient.create(AuthPostgres.dataSource());
  private final JdbcNotificationRepository repository = new JdbcNotificationRepository(jdbc);
  private final JdbcCompanyRepository notices = new JdbcCompanyRepository(jdbc, event -> {});

  private AccountId account() {
    UUID id = UUID.randomUUID();
    jdbc.sql("insert into accounts (id, is_candidate_enabled) values (:id, true)")
        .param("id", id)
        .update();
    return new AccountId(id);
  }

  private UUID noticeOf(AccountId account, NoticeType type) {
    notices.add(account, type, T0);
    return jdbc.sql("select id from account_notices where account_id = :a and notice_type = :t")
        .param("a", account.value())
        .param("t", type.name())
        .query(UUID.class)
        .single();
  }

  @Test
  void aNoticeIsFoundWithItsOwnerAndTypeAndAMissingOneIsEmpty() {
    AccountId ana = account();
    UUID id = noticeOf(ana, NoticeType.BACKUP_ACCEPTED);

    var found = repository.findNotice(id).orElseThrow();

    assertThat(found.account()).isEqualTo(ana);
    assertThat(found.type()).isEqualTo(NoticeType.BACKUP_ACCEPTED);
    assertThat(repository.findNotice(UUID.randomUUID())).isEmpty();
  }

  @Test
  void beginningTwiceOpensOneRowAndFinishingIsFinal() {
    UUID id = noticeOf(account(), NoticeType.BACKUP_REQUESTED);

    assertThat(repository.begin(id, T0)).isEqualTo(DeliveryStatus.PENDING);
    assertThat(repository.begin(id, T0)).isEqualTo(DeliveryStatus.PENDING);
    repository.recordFailedAttempt(id, T0);
    repository.finish(id, DeliveryStatus.SENT, null, T0.plusSeconds(5));
    // Una entrega ya cerrada no vuelve a cambiar: la bandeja puede repetir el evento.
    repository.finish(id, DeliveryStatus.SKIPPED, "NO_CONTACT", T0.plusSeconds(9));

    assertThat(repository.begin(id, T0)).isEqualTo(DeliveryStatus.SENT);
    assertThat(
            jdbc.sql("select attempts from notification_deliveries where notice_id = :id")
                .param("id", id)
                .query(Integer.class)
                .single())
        .isEqualTo(2);
  }

  // Base compartida entre clases: las filas de la purga van en una fecha que ninguna otra usa, para
  // que el corte no alcance entregas ajenas.
  private static final Instant ANCIENT = T0.minusSeconds(86_400L * 3_650);

  // TD-080: se borran las cerradas más viejas que el corte, nunca las pendientes ni las recientes.
  @Test
  void thePurgeRemovesOnlyClosedDeliveriesOlderThanTheCutoff() {
    UUID oldSent = noticeOf(account(), NoticeType.BACKUP_REQUESTED);
    UUID oldSkipped = noticeOf(account(), NoticeType.BACKUP_ACCEPTED);
    UUID oldPending = noticeOf(account(), NoticeType.BACKUP_REQUESTED);
    UUID recentSent = noticeOf(account(), NoticeType.BACKUP_REQUESTED);
    for (UUID id : List.of(oldSent, oldSkipped, oldPending, recentSent)) {
      repository.begin(id, ANCIENT);
    }
    repository.finish(oldSent, DeliveryStatus.SENT, null, ANCIENT);
    repository.finish(oldSkipped, DeliveryStatus.SKIPPED, "OPTED_OUT", ANCIENT);
    repository.finish(recentSent, DeliveryStatus.SENT, null, ANCIENT.plusSeconds(86_400));

    int purged = repository.purgeClosedBefore(ANCIENT.plusSeconds(3_600), 10);

    assertThat(purged).isEqualTo(2);
    assertThat(remaining(oldSent)).as("cerrada y vieja").isZero();
    assertThat(remaining(oldSkipped)).as("cerrada y vieja").isZero();
    assertThat(remaining(oldPending)).as("pendiente: nunca").isEqualTo(1);
    assertThat(remaining(recentSent)).as("reciente").isEqualTo(1);
    assertThat(repository.purgeClosedBefore(ANCIENT.plusSeconds(3_600), 10)).isZero();
  }

  @Test
  void theBatchLimitBoundsEachPass() {
    for (int i = 0; i < 3; i++) {
      UUID id = noticeOf(account(), NoticeType.BACKUP_REQUESTED);
      repository.begin(id, T0);
      repository.finish(id, DeliveryStatus.SENT, null, T0.minusSeconds(86_400L * 365 + i));
    }

    assertThat(repository.purgeClosedBefore(T0.minusSeconds(86_400L * 300), 2)).isEqualTo(2);
    assertThat(repository.purgeClosedBefore(T0.minusSeconds(86_400L * 300), 2))
        .isGreaterThanOrEqualTo(1);
  }

  private int remaining(UUID noticeId) {
    return jdbc.sql("select count(*) from notification_deliveries where notice_id = :id")
        .param("id", noticeId)
        .query(Integer.class)
        .single();
  }

  @Test
  void aSkippedDeliveryKeepsItsReason() {
    UUID id = noticeOf(account(), NoticeType.BACKUP_REQUESTED);
    repository.begin(id, T0);

    repository.finish(id, DeliveryStatus.SKIPPED, "OPTED_OUT", T0);

    assertThat(
            jdbc.sql("select reason from notification_deliveries where notice_id = :id")
                .param("id", id)
                .query(String.class)
                .single())
        .isEqualTo("OPTED_OUT");
  }

  @Test
  void aCategoryIsOnUntilTheUserChangesItAndTheLastChoiceWins() {
    AccountId ana = account();

    assertThat(repository.isEnabled(ana, NotificationCategory.INVITATIONS)).isTrue();
    assertThat(repository.explicit(ana)).isEmpty();

    repository.set(ana, NotificationCategory.INVITATIONS, false, T0);
    assertThat(repository.isEnabled(ana, NotificationCategory.INVITATIONS)).isFalse();
    assertThat(repository.isEnabled(ana, NotificationCategory.ACCOUNT)).isTrue();

    repository.set(ana, NotificationCategory.INVITATIONS, true, T0.plusSeconds(1));
    assertThat(repository.isEnabled(ana, NotificationCategory.INVITATIONS)).isTrue();
    assertThat(repository.explicit(ana)).containsEntry(NotificationCategory.INVITATIONS, true);
  }
}
