package com.usac.jobseeker.cv.application.usecase.importskilltaxonomy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.application.outbox.OutboxEvent;
import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.cv.application.support.Stamp;
import com.usac.jobseeker.cv.domain.model.EscoConcept;
import com.usac.jobseeker.cv.domain.model.LocalSeed;
import com.usac.jobseeker.cv.domain.model.SkillLabelKind;
import com.usac.jobseeker.cv.domain.model.SkillTaxonomy;
import com.usac.jobseeker.cv.domain.model.TaxonomyLabel;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ImportSkillTaxonomyServiceTest {

  private static final Instant NOW = Instant.parse("2026-12-08T10:00:00Z");
  private static final String ES =
      "/descargas/ESCO dataset - v1.2.1 - classification - es - csv.zip";
  private static final String SEED_HASH = "a".repeat(64);

  private final List<String> metrics = new ArrayList<>();
  private final List<OutboxEvent> events = new ArrayList<>();
  private final List<TaxonomyImport> imports = new ArrayList<>();
  private Optional<SkillTaxonomyStorePort.Fingerprint> last = Optional.empty();

  private final TaxonomySourcePort source =
      new TaxonomySourcePort() {
        @Override
        public TaxonomyFile read(String location) {
          return new TaxonomyFile(
              location.substring(location.lastIndexOf('/') + 1),
              "h-" + location.length(),
              Map.of("es", 1),
              List.of(
                  new EscoConcept(
                      EscoConcept.URI_PREFIX + "java",
                      List.of(new TaxonomyLabel("es", "Java", SkillLabelKind.PREFERRED)))));
        }

        @Override
        public LocalSeed localSeed() {
          return new LocalSeed(SEED_HASH, List.of(), List.of(), List.of());
        }
      };

  private final SkillTaxonomyStorePort store =
      new SkillTaxonomyStorePort() {
        @Override
        public Optional<Fingerprint> lastImport() {
          return last;
        }

        @Override
        public void replace(SkillTaxonomy taxonomy, TaxonomyImport imported) {
          imports.add(imported);
        }
      };

  private final ImportSkillTaxonomyService service =
      new ImportSkillTaxonomyService(
          source,
          store,
          events::add,
          (useCase, outcome) -> metrics.add(useCase + ":" + outcome),
          new Stamp(Clock.fixed(NOW, ZoneOffset.UTC), UUID::randomUUID));

  @Test
  void importsRecordsTheHashesAndAnnouncesTheVersion() {
    var result = service.execute(new ImportSkillTaxonomyCommand("v1.2.1", List.of(ES)));

    assertThat(result).isEqualTo(new ImportedTaxonomy("v1.2.1", true, 1, 1));
    TaxonomyImport imported = imports.getFirst();
    assertThat(imported.localSeedSha256()).isEqualTo(SEED_HASH);
    assertThat(imported.files())
        .extracting(TaxonomyFile::sha256)
        .containsExactly("h-" + ES.length());
    assertThat(imported.importedAt()).isEqualTo(NOW);
    OutboxEvent event = events.getFirst();
    assertThat(event.eventType())
        .isEqualTo(com.usac.jobseeker.cv.domain.event.SkillTaxonomyImported.EVENT_TYPE);
    assertThat(event.aggregateId()).isEqualTo(imported.id());
    assertThat(event.payload()).contains("\"version\":\"v1.2.1\"");
    assertThat(metrics).containsExactly("import_skill_taxonomy:imported");
  }

  // Control D2: lo mismo dos veces no escribe ni avisa; cambiar la semilla sí vuelve a importar.
  @Test
  void theSameVersionFilesAndSeedAreANoOp() {
    last =
        Optional.of(
            new SkillTaxonomyStorePort.Fingerprint(
                "v1.2.1", Set.of("h-" + ES.length()), SEED_HASH));

    var result = service.execute(new ImportSkillTaxonomyCommand("v1.2.1", List.of(ES)));

    assertThat(result.applied()).isFalse();
    assertThat(imports).isEmpty();
    assertThat(events).isEmpty();
    assertThat(metrics).containsExactly("import_skill_taxonomy:unchanged");

    last =
        Optional.of(
            new SkillTaxonomyStorePort.Fingerprint(
                "v1.2.1", Set.of("h-" + ES.length()), "b".repeat(64)));
    assertThat(service.execute(new ImportSkillTaxonomyCommand("v1.2.1", List.of(ES))).applied())
        .isTrue();
  }

  @Test
  void aMalformedVersionNoFilesOrAFileOfAnotherVersionAreRejected() {
    assertThatThrownBy(() -> service.execute(new ImportSkillTaxonomyCommand("1.2", List.of())))
        .isInstanceOfSatisfying(
            ValidationFailedException.class,
            e ->
                assertThat(e.violations())
                    .extracting(FieldViolation::code)
                    .containsExactly("INVALID_VALUE", "REQUIRED"));
    assertThatThrownBy(() -> service.execute(new ImportSkillTaxonomyCommand("v1.2.0", List.of(ES))))
        .isInstanceOfSatisfying(
            ValidationFailedException.class,
            e ->
                assertThat(e.violations())
                    .extracting(FieldViolation::code)
                    .containsExactly("VERSION_MISMATCH"));
    assertThat(imports).isEmpty();
    assertThat(metrics)
        .containsExactly("import_skill_taxonomy:invalid", "import_skill_taxonomy:invalid");
  }
}
