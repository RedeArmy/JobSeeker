package com.usac.jobseeker.job.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.infrastructure.JobPostgres;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Las consultas de exportación de este módulo contra su propio esquema (REQ-C-05, ADR-0032): quien
 * no tiene datos recibe listas vacías, nunca los de otro. El contenido se prueba en `app`.
 */
class JdbcJobPersonalDataTest {

  private final JdbcJobPersonalData data =
      new JdbcJobPersonalData(JdbcClient.create(JobPostgres.dataSource()));

  @Test
  void everySectionIsQueriedAndAnUnknownAccountGetsNothing() {
    var sections = data.sections(new AccountId(UUID.randomUUID()));

    assertThat(sections.keySet())
        .containsExactlyInAnyOrder(
            "jobPostings",
            "jobPostingTransfers",
            "eligibilityInvitations",
            "savedQuestions",
            "savedSearches");
    assertThat(sections.values()).allMatch("[]"::equals);
    assertThat(data.files(new AccountId(UUID.randomUUID()))).isEmpty();
  }
}
