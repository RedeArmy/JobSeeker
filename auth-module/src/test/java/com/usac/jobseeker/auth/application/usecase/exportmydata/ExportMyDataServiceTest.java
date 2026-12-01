package com.usac.jobseeker.auth.application.usecase.exportmydata;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.application.audit.AuditEntry;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ExportMyDataServiceTest {

  private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");

  private final AccountId account = new AccountId(UUID.randomUUID());
  private final List<AuditEntry> audited = new ArrayList<>();

  private ExportMyDataService service(PersonalDataPort... sources) {
    return new ExportMyDataService(
        List.of(sources), audited::add, (u, o) -> {}, Clock.fixed(NOW, ZoneOffset.UTC));
  }

  private static PersonalDataPort section(String name) {
    return id -> Map.of(name, "[]");
  }

  @Test
  void theSectionsOfEveryModuleAreJoinedInAStableOrderAndItIsAudited() {
    var file = new ExportedFile("cv/1.pdf", () -> Optional.of(new byte[] {1}));
    PersonalDataPort withFile =
        new PersonalDataPort() {
          @Override
          public Map<String, String> sections(AccountId id) {
            return Map.of("zeta", "[1]");
          }

          @Override
          public List<ExportedFile> files(AccountId id) {
            return List.of(file);
          }
        };

    var export = service(withFile, section("alfa")).execute(new ExportMyDataQuery(account));

    assertThat(export.generatedAt()).isEqualTo(NOW);
    assertThat(export.sections().keySet()).containsExactly("alfa", "zeta");
    assertThat(export.files()).containsExactly(file);
    assertThat(audited)
        .singleElement()
        .satisfies(e -> assertThat(e.action()).isEqualTo("ACCOUNT_DATA_EXPORTED"));
  }

  @Test
  void twoModulesWithTheSameSectionAreAnErrorInsteadOfLosingData() {
    var service = service(section("a"), section("a"));
    var query = new ExportMyDataQuery(account);

    assertThatThrownBy(() -> service.execute(query)).isInstanceOf(IllegalStateException.class);
    assertThat(audited).isEmpty();
  }
}
