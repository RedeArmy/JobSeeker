package com.usac.jobseeker.auth.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.auth.domain.event.AccountNoticeCreated;
import com.usac.jobseeker.auth.domain.model.CompanyMembership;
import com.usac.jobseeker.auth.domain.model.CompanyNameKey;
import com.usac.jobseeker.auth.domain.model.NoticeType;
import com.usac.jobseeker.auth.infrastructure.AuthPostgres;
import com.usac.jobseeker.common.application.outbox.OutboxEvent;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Empresas, respaldos y avisos contra PostgreSQL 17 (ADR-0032). */
class JdbcCompanyRepositoryTest {

  private static final Instant T0 = Instant.parse("2026-11-29T10:00:00Z");

  private final JdbcClient jdbc = JdbcClient.create(AuthPostgres.dataSource());
  private final List<OutboxEvent> published = new ArrayList<>();
  private final JdbcCompanyRepository repository = new JdbcCompanyRepository(jdbc, published::add);

  private AccountId account() {
    UUID id = UUID.randomUUID();
    jdbc.sql("insert into accounts (id, is_recruiter_enabled) values (:id, true)")
        .param("id", id)
        .update();
    return new AccountId(id);
  }

  private CompanyMembership member(String name) {
    AccountId id = account();
    assertThat(repository.requestMembership(id, name, T0)).isTrue();
    return repository.approve(id, T0).orElseThrow();
  }

  // ADR-0022: el aviso y el evento que lo lleva al correo nacen juntos y sin datos personales.
  @Test
  void addingANoticePublishesAnEventForItWithOnlyIdentifiers() {
    AccountId ana = account();

    repository.add(ana, NoticeType.BACKUP_REQUESTED, T0);

    assertThat(published).hasSize(1);
    OutboxEvent event = published.get(0);
    assertThat(event.eventType()).isEqualTo(AccountNoticeCreated.EVENT_TYPE);
    assertThat(event.aggregateType()).isEqualTo(AccountNoticeCreated.AGGREGATE_TYPE);
    assertThat(event.aggregateVersion()).isEqualTo(T0.toEpochMilli());
    assertThat(event.payload())
        .contains(event.aggregateId().toString(), ana.toString())
        .doesNotContain("BACKUP_REQUESTED");
    assertThat(
            jdbc.sql("select notice_type from account_notices where id = :id")
                .param("id", event.aggregateId())
                .query(String.class)
                .single())
        .isEqualTo("BACKUP_REQUESTED");
  }

  @Test
  void oneLiveRequestPerAccountAndOneCompanyPerNameIgnoringCase() {
    String name = "Acme " + UUID.randomUUID();
    AccountId ana = account();

    assertThat(repository.requestMembership(ana, name, T0)).isTrue();
    assertThat(repository.requestMembership(ana, "Otra", T0)).isFalse();
    assertThat(repository.pendingRequests(1_000))
        .anySatisfy(m -> assertThat(m.account()).isEqualTo(ana));
    CompanyMembership approved = repository.approve(ana, T0).orElseThrow();
    CompanyMembership other = member(name.toUpperCase(java.util.Locale.ROOT));

    assertThat(approved.isActive()).isTrue();
    assertThat(other.companyId()).isEqualTo(approved.companyId());
    assertThat(repository.activeMembers(approved.companyId()))
        .containsExactlyInAnyOrder(ana, other.account());
    // ADR-0035 D4: aprobar registra el nombre propio con la clave normalizada, una sola vez aunque
    // la empresa se reencuentre por su nombre en mayúsculas.
    assertThat(
            new JdbcCompanyAliasRepository(JdbcClient.create(AuthPostgres.dataSource()))
                .aliasesOf(approved.companyId()))
        .singleElement()
        .satisfies(
            a -> {
              assertThat(a.ownName()).isTrue();
              assertThat(a.key()).isEqualTo(CompanyNameKey.of(name));
            });
    assertThat(repository.approve(ana, T0)).isEmpty();
    assertThat(repository.reject(ana, T0)).isFalse();
    assertThat(repository.end(ana, T0)).isTrue();
    assertThat(repository.liveMembership(ana)).isEmpty();
    assertThat(repository.requestMembership(ana, name, T0)).isTrue();
    assertThat(repository.reject(ana, T0)).isTrue();
  }

  @Test
  void aBackupIsReplacedAcceptedAndRemoved() {
    String name = "Backup " + UUID.randomUUID();
    CompanyMembership ana = member(name);
    AccountId beto = member(name).account();
    AccountId carla = member(name).account();

    repository.saveBackup(ana.account(), beto, ana.companyId(), T0);
    assertThat(repository.acceptBackup(ana.account(), carla, T0)).isFalse();
    assertThat(repository.acceptBackup(ana.account(), beto, T0)).isTrue();
    assertThat(repository.backing(beto))
        .singleElement()
        .satisfies(b -> assertThat(b.accepted()).isTrue());
    repository.saveBackup(ana.account(), carla, ana.companyId(), T0);

    assertThat(repository.backupOf(ana.account()))
        .hasValueSatisfying(
            b -> {
              assertThat(b.backup()).isEqualTo(carla);
              assertThat(b.accepted()).isFalse();
            });
    assertThat(repository.removeBackup(ana.account())).isTrue();
    assertThat(repository.removeBackup(ana.account())).isFalse();
  }

  @Test
  void noticesAreListedNewestFirstAndMarkedRead() {
    AccountId ana = account();
    repository.add(ana, NoticeType.BACKUP_REMOVED, T0);
    repository.add(ana, NoticeType.POSTINGS_RECEIVED, T0.plusSeconds(5));

    assertThat(repository.latest(ana, 10))
        .extracting(com.usac.jobseeker.auth.application.support.NoticeStorePort.Notice::type)
        .containsExactly(NoticeType.POSTINGS_RECEIVED, NoticeType.BACKUP_REMOVED);
    assertThat(repository.countUnread(ana)).isEqualTo(2);
    // TD-061: el tipo, la ventana y la lectura deciden si un aviso agrupa al siguiente.
    assertThat(repository.hasUnreadSince(ana, NoticeType.POSTINGS_RECEIVED, T0)).isTrue();
    assertThat(repository.hasUnreadSince(ana, NoticeType.POSTINGS_RECEIVED, T0.plusSeconds(6)))
        .isFalse();
    assertThat(repository.hasUnreadSince(ana, NoticeType.APPLICATION_UPDATED, T0)).isFalse();
    repository.markAllRead(ana, T0.plusSeconds(9));
    assertThat(repository.hasUnreadSince(ana, NoticeType.POSTINGS_RECEIVED, T0)).isFalse();
    assertThat(repository.countUnread(ana)).isZero();
    assertThat(repository.latest(ana, 1))
        .singleElement()
        .satisfies(n -> assertThat(n.read()).isTrue());
  }
}
