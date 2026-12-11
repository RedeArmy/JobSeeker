package com.usac.jobseeker.cv.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.domain.model.CandidateDetails;
import com.usac.jobseeker.cv.domain.model.CandidateProfile;
import com.usac.jobseeker.cv.domain.model.CandidateProfileId;
import com.usac.jobseeker.cv.domain.model.RecruiterTemplate;
import com.usac.jobseeker.cv.domain.model.TemplateBranding;
import com.usac.jobseeker.cv.infrastructure.CvPostgres;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Las plantillas y sus exportaciones contra Postgres real: dueño, tope, versión y logo. */
class JdbcRecruiterTemplateRepositoryTest {

  private static final Instant T0 = Instant.now().truncatedTo(ChronoUnit.MICROS);

  private final JdbcClient jdbc = JdbcClient.create(CvPostgres.dataSource());
  private final JdbcRecruiterTemplateRepository store = new JdbcRecruiterTemplateRepository(jdbc);
  private final TransactionTemplate tx =
      new TransactionTemplate(new DataSourceTransactionManager(CvPostgres.dataSource()));

  private AccountId recruiter() {
    AccountId account = new AccountId(UUID.randomUUID());
    jdbc.sql("insert into accounts (id, is_recruiter_enabled) values (:id, true)")
        .param("id", account.value())
        .update();
    return account;
  }

  private RecruiterTemplate template(AccountId owner, String name) {
    return RecruiterTemplate.create(
        UUID.randomUUID(), owner, TemplateBranding.of(name, "Acme", "#aabbcc", null, "Pie"), T0);
  }

  private boolean insert(RecruiterTemplate template, int limit) {
    return Boolean.TRUE.equals(tx.execute(status -> store.insertIfUnderLimit(template, limit)));
  }

  @Test
  void aTemplateIsReadBackIdenticalAndOnlyByItsOwner() {
    AccountId owner = recruiter();
    RecruiterTemplate created = template(owner, "Mi agencia");

    assertThat(insert(created, 10)).isTrue();

    assertThat(store.findOwned(owner, created.id())).contains(created);
    assertThat(store.findOwned(recruiter(), created.id())).isEmpty();
    assertThat(store.findByOwner(owner)).containsExactly(created);
    assertThat(store.findByOwner(recruiter())).isEmpty();
  }

  @Test
  void theLimitIsEnforcedPerRecruiterWithoutAffectingAnother() {
    AccountId owner = recruiter();
    for (int i = 0; i < 3; i++) {
      assertThat(insert(template(owner, "P" + i), 3)).isTrue();
    }

    assertThat(insert(template(owner, "Otra"), 3)).isFalse();
    assertThat(insert(template(recruiter(), "De otro"), 3)).isTrue();
  }

  @Test
  void anUpdateOnlyWinsWithTheExpectedVersionAndForTheOwner() {
    AccountId owner = recruiter();
    RecruiterTemplate created = template(owner, "Antes");
    insert(created, 10);
    RecruiterTemplate edited =
        created.edit(TemplateBranding.of("Después", null, null, null, null), T0);

    assertThat(store.updateIfVersion(edited, 5)).isFalse();
    assertThat(store.updateIfVersion(edited, 1)).isTrue();
    assertThat(store.updateIfVersion(edited, 1)).isFalse();
    assertThat(store.findOwned(owner, created.id()).orElseThrow().branding().name())
        .isEqualTo("Después");
  }

  @Test
  void aLogoIsStoredReplacedAndRemovedAndBumpsTheVersion() {
    AccountId owner = recruiter();
    RecruiterTemplate created = template(owner, "Con logo");
    insert(created, 10);

    assertThat(store.replaceLogo(owner, created.id(), new byte[] {1, 2, 3}, "image/png", T0))
        .isTrue();
    RecruiterTemplate withLogo = store.findOwned(owner, created.id()).orElseThrow();
    assertThat(withLogo.logo()).containsExactly(1, 2, 3);
    assertThat(withLogo.logoType()).isEqualTo("image/png");
    assertThat(withLogo.version()).isEqualTo(2);

    assertThat(store.replaceLogo(recruiter(), created.id(), new byte[] {9}, "image/png", T0))
        .isFalse();
    assertThat(store.replaceLogo(owner, created.id(), null, null, T0)).isTrue();
    assertThat(store.findOwned(owner, created.id()).orElseThrow().hasLogo()).isFalse();
  }

  @Test
  void theDatabaseRepeatsTheColorAndLogoRules() {
    AccountId owner = recruiter();
    RecruiterTemplate created = template(owner, "Reglas");
    insert(created, 10);

    assertThatThrownBy(
            () ->
                jdbc.sql("update recruiter_templates set primary_color = 'red' where id = :id")
                    .param("id", created.id())
                    .update())
        .isInstanceOf(DataIntegrityViolationException.class);
    assertThatThrownBy(
            () ->
                jdbc.sql("update recruiter_templates set logo = '\\x01'::bytea where id = :id")
                    .param("id", created.id())
                    .update())
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void deletingIsScopedToTheOwnerAndKeepsTheExportHistory() {
    AccountId owner = recruiter();
    RecruiterTemplate created = template(owner, "Se borra");
    insert(created, 10);
    CandidateProfileId candidate = candidate();
    store.insert(UUID.randomUUID(), created.id(), owner, candidate, true, T0);

    assertThat(store.delete(recruiter(), created.id())).isFalse();
    assertThat(store.delete(owner, created.id())).isTrue();
    assertThat(store.delete(owner, created.id())).isFalse();

    assertThat(
            jdbc.sql(
                    "select count(*) from branded_cv_exports where recruiter_account_id = :owner"
                        + " and recruiter_template_id is null and include_contact")
                .param("owner", owner.value())
                .query(Long.class)
                .single())
        .isEqualTo(1L);
  }

  private CandidateProfileId candidate() {
    AccountId account = new AccountId(UUID.randomUUID());
    jdbc.sql("insert into accounts (id, is_candidate_enabled) values (:id, true)")
        .param("id", account.value())
        .update();
    jdbc.sql(
            "insert into professional_profiles (id, account_id, full_name, version, updated_at)"
                + " values (gen_random_uuid(), :id, 'Luis', 1, now())")
        .param("id", account.value())
        .update();
    CandidateProfile profile =
        CandidateProfile.create(
            new CandidateProfileId(UUID.randomUUID()),
            account,
            CandidateDetails.of(
                "l@example.test", null, null, null, null, false, null, null, null, null),
            T0);
    new JdbcCandidateProfileRepository(jdbc).insertIfAbsent(profile);
    return profile.id();
  }
}
