package com.usac.jobseeker.matching.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.matching.infrastructure.MatchingPostgres;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Las consultas de exportación de este módulo contra su propio esquema (REQ-C-05, ADR-0032): quien
 * no tiene datos recibe listas vacías, nunca los de otro. El contenido se prueba en `app`.
 */
class JdbcMatchingPersonalDataTest {

  private final JdbcMatchingPersonalData data =
      new JdbcMatchingPersonalData(JdbcClient.create(MatchingPostgres.dataSource()));

  @Test
  void everySectionIsQueriedAndAnUnknownAccountGetsNothing() {
    var sections = data.sections(new AccountId(UUID.randomUUID()));

    assertThat(sections.keySet())
        .containsExactlyInAnyOrder(
            "compatibilityScores",
            "compatibilityScoreHistory",
            "shownInSuggestions",
            "suggestionsISaw",
            "matchFeedbackGiven");
    assertThat(sections.values()).allMatch("[]"::equals);
    assertThat(data.files(new AccountId(UUID.randomUUID()))).isEmpty();
  }
}
