package com.usac.jobseeker.auth.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.auth.application.usecase.suggestcompanynames.SuggestCompanyNamesService;
import com.usac.jobseeker.auth.infrastructure.AuthPostgres;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Las sugerencias de empresa contra PostgreSQL real (ADR-0032, ADR-0035 D4). */
class JdbcCompanyNamesTest {

  private final JdbcClient jdbc = JdbcClient.create(AuthPostgres.dataSource());
  private final SuggestCompanyNamesService suggest =
      new SuggestCompanyNamesService(new JdbcCompanyNames(jdbc));

  @Test
  void suggestsByAnyPartOfTheNameAndNeverTreatsInputAsAWildcard() {
    String mark = UUID.randomUUID().toString().substring(0, 8);
    for (String name : new String[] {"Zeta " + mark, "Alfa " + mark + " S.A."}) {
      jdbc.sql("insert into companies (id, name, created_at) values (:id, :name, now())")
          .param("id", UUID.randomUUID())
          .param("name", name)
          .update();
    }

    assertThat(suggest.execute(" " + mark.toUpperCase(java.util.Locale.ROOT) + " "))
        .containsExactly("Alfa " + mark + " S.A.", "Zeta " + mark);
    assertThat(suggest.execute("%_")).isEmpty();
    assertThat(suggest.execute("a")).isEmpty();
    assertThat(suggest.execute(null)).isEmpty();
  }
}
