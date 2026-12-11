package com.usac.jobseeker.cv.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.domain.model.Anonymization;
import com.usac.jobseeker.cv.domain.model.ProfessionalIdentity;
import com.usac.jobseeker.cv.domain.model.ProfessionalProfile;
import com.usac.jobseeker.cv.domain.model.ProfessionalProfileId;
import com.usac.jobseeker.cv.domain.model.RecruiterDetails;
import com.usac.jobseeker.cv.domain.model.RecruiterProfile;
import com.usac.jobseeker.cv.infrastructure.CvPostgres;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;

/** `recruiter_profiles` contra Postgres real: una fila por cuenta, versión y lista de áreas. */
class JdbcRecruiterProfileRepositoryTest {

  private static final Instant T0 = Instant.now().truncatedTo(ChronoUnit.MICROS);

  private final JdbcClient jdbc = JdbcClient.create(CvPostgres.dataSource());
  private final JdbcRecruiterProfileRepository store = new JdbcRecruiterProfileRepository(jdbc);
  private final JdbcProfessionalProfileRepository professionals =
      new JdbcProfessionalProfileRepository(jdbc);

  private AccountId recruiter() {
    AccountId account = new AccountId(UUID.randomUUID());
    jdbc.sql("insert into accounts (id, is_recruiter_enabled) values (:id, true)")
        .param("id", account.value())
        .update();
    return account;
  }

  private RecruiterProfile profile(AccountId account, String company, List<String> areas) {
    return RecruiterProfile.create(
        UUID.randomUUID(), account, RecruiterDetails.of(company, areas), T0);
  }

  @Test
  void aProfileIsReadBackIdenticalWithItsAreas() {
    AccountId account = recruiter();
    RecruiterProfile created = profile(account, "Acme", List.of("Tech", "Finanzas"));

    assertThat(store.insert(created)).isTrue();

    assertThat(store.findByAccount(account)).contains(created);
    assertThat(store.findByAccount(recruiter())).isEmpty();
  }

  @Test
  void aProfileWithoutCompanyOrAreasRoundTrips() {
    AccountId account = recruiter();
    RecruiterProfile bare = profile(account, null, List.of());

    store.insert(bare);

    assertThat(store.findByAccount(account)).contains(bare);
  }

  @Test
  void onlyOneRowPerAccountEvenWhenTwoCreateAtOnce() {
    AccountId account = recruiter();

    assertThat(store.insert(profile(account, "Uno", List.of()))).isTrue();
    assertThat(store.insert(profile(account, "Dos", List.of()))).isFalse();

    assertThat(store.findByAccount(account).orElseThrow().details().company()).isEqualTo("Uno");
  }

  @Test
  void anUpdateOnlyWinsWithTheExpectedVersion() {
    AccountId account = recruiter();
    RecruiterProfile created = profile(account, "Acme", List.of());
    store.insert(created);
    RecruiterProfile edited = created.edit(RecruiterDetails.of("Otra", List.of("Tech")), T0);

    assertThat(store.updateIfVersion(edited, 7)).isFalse();
    assertThat(store.updateIfVersion(edited, 1)).isTrue();
    assertThat(store.updateIfVersion(edited, 1)).isFalse();

    assertThat(store.findByAccount(account)).contains(edited);
  }

  @Test
  void theDatabaseRepeatsTheLimits() {
    AccountId account = recruiter();

    String tooLong = "x".repeat(121);

    assertThatThrownBy(() -> insertWithCompany(account, tooLong))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  private void insertWithCompany(AccountId account, String company) {
    jdbc.sql(
            "insert into recruiter_profiles (id, account_id, company_name, version, created_at,"
                + " updated_at) values (:id, :account, :company, 1, now(), now())")
        .param("id", UUID.randomUUID())
        .param("account", account.value())
        .param("company", company)
        .update();
  }

  // BR-DATA-05: el perfil profesional anonimizado deja de encontrarse por su identificador público.
  @Test
  void anAnonymizedProfileIsNoLongerFoundByItsPublicId() {
    AccountId account = recruiter();
    ProfessionalProfileId id = new ProfessionalProfileId(UUID.randomUUID());
    professionals.insertIfAbsent(
        ProfessionalProfile.create(id, account, ProfessionalIdentity.of("Ana", null, null), T0));

    assertThat(professionals.findById(id)).isPresent();
    assertThat(professionals.findById(new ProfessionalProfileId(UUID.randomUUID()))).isEmpty();

    new JdbcAnonymizationRepository(jdbc)
        .anonymizeProfessional(account, Anonymization.PLACEHOLDER_NAME, T0);

    assertThat(professionals.findById(id)).isEmpty();
  }
}
