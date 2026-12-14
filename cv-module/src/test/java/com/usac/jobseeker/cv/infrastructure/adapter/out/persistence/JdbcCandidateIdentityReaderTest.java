package com.usac.jobseeker.cv.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.cv.application.usecase.getcandidateidentities.CandidateIdentity;
import com.usac.jobseeker.cv.infrastructure.CvPostgres;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Las identidades de los sugeridos contra Postgres real (ADR-0032, ADR-0035). */
class JdbcCandidateIdentityReaderTest {

  private final JdbcClient jdbc = JdbcClient.create(CvPostgres.dataSource());
  private final JdbcCandidateIdentityReader reader = new JdbcCandidateIdentityReader(jdbc);

  @Test
  void onlyDiscoverableProfilesComeBackWithTheirHistoryNewestFirst() {
    UUID visible = profile(true);
    UUID hidden = profile(false);
    experience(visible, "Antes", "2018-01-01", "2019-01-01");
    experience(visible, "Ahora", "2020-01-01", null);
    jdbc.sql(
            "insert into education_entries (id, professional_profile_id, institution, degree,"
                + " completion_date) select :id, p.id, 'USAC', 'Ingeniería', date '2017-11-30'"
                + " from professional_profiles p join candidate_profiles c"
                + " on c.account_id = p.account_id where c.id = :candidate")
        .param("id", UUID.randomUUID())
        .param("candidate", visible)
        .update();

    var found = reader.discoverable(List.of(visible, hidden, UUID.randomUUID()));

    assertThat(found).containsOnlyKeys(visible);
    CandidateIdentity identity = found.get(visible).identity();
    assertThat(identity.fullName()).isEqualTo("Ana Ejemplo");
    assertThat(identity.positions())
        .extracting(CandidateIdentity.Position::title)
        .containsExactly("Ahora", "Antes");
    assertThat(identity.positions().get(0).endDate()).isNull();
    assertThat(identity.studies())
        .containsExactly(
            new CandidateIdentity.Study("Ingeniería", "USAC", LocalDate.of(2017, 11, 30)));
  }

  private UUID profile(boolean discoverable) {
    UUID account = UUID.randomUUID();
    UUID candidate = UUID.randomUUID();
    jdbc.sql("insert into accounts (id, is_candidate_enabled) values (:id, true)")
        .param("id", account)
        .update();
    jdbc.sql(
            "insert into professional_profiles (id, account_id, full_name)"
                + " values (:id, :account, 'Ana Ejemplo')")
        .param("id", UUID.randomUUID())
        .param("account", account)
        .update();
    jdbc.sql(
            "insert into candidate_profiles (id, account_id, contact_email, availability_status,"
                + " discoverable) values (:id, :account, 'ana@example.test', 'OPEN', :visible)")
        .param("id", candidate)
        .param("account", account)
        .param("visible", discoverable)
        .update();
    return candidate;
  }

  private void experience(UUID candidate, String title, String from, String to) {
    jdbc.sql(
            "insert into experiences (id, professional_profile_id, company, title, start_date,"
                + " end_date) select :id, p.id, 'Acme', :title, cast(:from as date),"
                + " cast(:to as date) from professional_profiles p join candidate_profiles c"
                + " on c.account_id = p.account_id where c.id = :candidate")
        .param("id", UUID.randomUUID())
        .param("title", title)
        .param("from", from)
        .param("to", to, java.sql.Types.VARCHAR)
        .param("candidate", candidate)
        .update();
  }
}
