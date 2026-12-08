package com.usac.jobseeker.cv.infrastructure.adapter.out.esco;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.cv.domain.model.EscoConcept;
import com.usac.jobseeker.cv.domain.model.LocalSeed;
import com.usac.jobseeker.cv.domain.model.SkillLabelKind;
import com.usac.jobseeker.cv.domain.model.SkillTaxonomy;
import com.usac.jobseeker.cv.domain.model.TaxonomyLabel;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** El lector con zip pequeños de la misma forma que los de ESCO v1.2.1. */
class EscoZipTaxonomySourceTest {

  private static final String HEADER =
      "conceptType,conceptUri,skillType,reuseLevel,preferredLabel,altLabels,hiddenLabels,status\n";
  private static final String JAVA = EscoConcept.URI_PREFIX + "java";

  @TempDir Path dir;

  private final EscoZipTaxonomySource source =
      new EscoZipTaxonomySource(Set.of("es", "en"), "taxonomy/local-skills.csv");

  private Path zip(String name, Map<String, String> entries) throws IOException {
    Path path = dir.resolve(name);
    try (OutputStream out = Files.newOutputStream(path);
        ZipOutputStream zip = new ZipOutputStream(out)) {
      for (var entry : entries.entrySet()) {
        zip.putNextEntry(new ZipEntry(entry.getKey()));
        zip.write(entry.getValue().getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
      }
    }
    return path;
  }

  // Las etiquetas alternativas van varias en un campo entrecomillado, una por línea; solo se leen
  // los idiomas configurados y los conceptos `released`.
  @Test
  void readsMultilineLabelsOnlyConfiguredLanguagesAndReleasedConcepts() throws IOException {
    Path path =
        zip(
            "ESCO dataset - v1.2.1 - classification - es - csv.zip",
            Map.of(
                "skills_es.csv",
                HEADER
                    + "KnowledgeSkillCompetence,"
                    + JAVA
                    + ",knowledge,x,Java,\"Java SE\nJ2EE\",\"JDK\",released\n"
                    + "KnowledgeSkillCompetence,"
                    + EscoConcept.URI_PREFIX
                    + "old,knowledge,x,Viejo,,,obsolete\n",
                "skills_fr.csv",
                HEADER,
                "occupations_es.csv",
                "nada"));

    var file = source.read(path.toString());

    assertThat(file.name()).isEqualTo("ESCO dataset - v1.2.1 - classification - es - csv.zip");
    assertThat(file.sha256()).hasSize(64);
    assertThat(file.rowsByLanguage()).containsExactly(Map.entry("es", 2));
    assertThat(file.concepts())
        .singleElement()
        .satisfies(
            c ->
                assertThat(c.labels())
                    .containsExactly(
                        new TaxonomyLabel("es", "Java", SkillLabelKind.PREFERRED),
                        new TaxonomyLabel("es", "Java SE", SkillLabelKind.ALTERNATIVE),
                        new TaxonomyLabel("es", "J2EE", SkillLabelKind.ALTERNATIVE),
                        new TaxonomyLabel("es", "JDK", SkillLabelKind.HIDDEN)));
  }

  @Test
  void aZipWithoutSkillsOrWithForeignContentIsRejected() throws IOException {
    Path empty = zip("vacio.zip", Map.of("occupations_es.csv", HEADER));
    Path foreign =
        zip(
            "ajeno.zip",
            Map.of("skills_es.csv", HEADER + "x,http://example.test/x,k,x,Algo,,,released\n"));
    Path broken = zip("roto.zip", Map.of("skills_es.csv", "a,b\n1,2\n"));

    assertThatThrownBy(() -> source.read(empty.toString()))
        .satisfies(e -> assertThat(codes(e)).containsExactly("NO_SKILLS_FILE"));
    assertThatThrownBy(() -> source.read(foreign.toString()))
        .satisfies(e -> assertThat(codes(e)).containsExactly("INVALID_CONTENT"));
    assertThatThrownBy(() -> source.read(broken.toString()))
        .satisfies(e -> assertThat(codes(e)).containsExactly("INVALID_CONTENT"));
  }

  // Una entrada que al descomprimirse pasa del tope se corta sin leerla entera.
  @Test
  void anEntryLargerThanTheLimitIsCut() throws IOException {
    Path big =
        zip(
            "grande.zip",
            Map.of("skills_es.csv", HEADER + ("x," + JAVA + ",k,x,Java,,,released\n").repeat(200)));
    var small = new EscoZipTaxonomySource(Set.of("es"), "taxonomy/local-skills.csv", 1_000);

    assertThatThrownBy(() -> small.read(big.toString()))
        .satisfies(e -> assertThat(codes(e)).containsExactly("TOO_LARGE"));
  }

  // La semilla versionada se lee entera y es coherente con las URI que nombra (comprobadas contra
  // ESCO v1.2.1 al curarla): sin ESCO no se puede validar aquí, solo su forma.
  @Test
  void theVersionedSeedParses() {
    var seed = source.localSeed();

    assertThat(seed.sha256()).hasSize(64);
    assertThat(seed.concepts())
        .extracting(LocalSeed.Concept::key)
        .contains("docker", "react", "nodejs");
    assertThat(seed.labels())
        .allSatisfy(l -> assertThat(l.escoUri()).startsWith(EscoConcept.URI_PREFIX));
    assertThat(seed.blocked()).extracting(LocalSeed.Blocked::key).contains("R", "git", "Spark");
    var uris =
        seed.labels().stream().map(l -> new EscoConcept(l.escoUri(), java.util.List.of())).toList();
    assertThat(SkillTaxonomy.of(uris, seed).local()).hasSize(seed.concepts().size());
  }

  private static java.util.List<String> codes(Throwable e) {
    assertThat(e).isInstanceOf(ValidationFailedException.class);
    return ((ValidationFailedException) e).violations().stream().map(FieldViolation::code).toList();
  }
}
