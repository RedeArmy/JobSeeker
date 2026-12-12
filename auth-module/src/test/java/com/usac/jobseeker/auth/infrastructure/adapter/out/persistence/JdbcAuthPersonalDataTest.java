package com.usac.jobseeker.auth.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.auth.infrastructure.AuthPostgres;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Las consultas de exportación de este módulo contra su propio esquema (REQ-C-05, ADR-0032): quien
 * no tiene datos recibe listas vacías, nunca los de otro. El contenido se prueba en `app`.
 */
class JdbcAuthPersonalDataTest {

  private final JdbcAuthPersonalData data =
      new JdbcAuthPersonalData(JdbcClient.create(AuthPostgres.dataSource()));

  @Test
  void everySectionIsQueriedAndAnUnknownAccountGetsNothing() {
    var sections = data.sections(new AccountId(UUID.randomUUID()));

    assertThat(sections.keySet())
        .containsExactlyInAnyOrder(
            "account",
            "legalAcceptances",
            "companyMemberships",
            "backups",
            "recruiterVerification",
            "recruiterEndorsements",
            "notices",
            "contact",
            "notificationPreferences",
            "notificationDeliveries",
            "activity",
            "surveyResponses",
            "surveyDismissals",
            "abuseReportsMade");
    assertThat(sections.values()).allMatch("[]"::equals);
    assertThat(data.files(new AccountId(UUID.randomUUID()))).isEmpty();
  }
}
