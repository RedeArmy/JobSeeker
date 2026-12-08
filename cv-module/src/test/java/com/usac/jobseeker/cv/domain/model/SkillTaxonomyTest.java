package com.usac.jobseeker.cv.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import java.util.List;
import org.junit.jupiter.api.Test;

class SkillTaxonomyTest {

  private static final String JAVA = EscoConcept.URI_PREFIX + "java";

  private static TaxonomyLabel es(String label, SkillLabelKind kind) {
    return new TaxonomyLabel("es", label, kind);
  }

  private static LocalSeed seed(
      List<LocalSeed.Concept> concepts, List<LocalSeed.Label> labels, List<LocalSeed.Blocked> b) {
    return new LocalSeed("0".repeat(64), concepts, labels, b);
  }

  // El mismo concepto llega una vez por idioma; se une por URI y las etiquetas no útiles se caen.
  @Test
  void joinsLanguagesByUriAndDropsUnusableLabels() {
    var taxonomy =
        SkillTaxonomy.of(
            List.of(
                new EscoConcept(
                    JAVA,
                    List.of(
                        es("Java", SkillLabelKind.PREFERRED),
                        es("  ", SkillLabelKind.ALTERNATIVE))),
                new EscoConcept(
                    JAVA,
                    List.of(
                        new TaxonomyLabel("en", "Java", SkillLabelKind.PREFERRED),
                        new TaxonomyLabel("en", "x".repeat(201), SkillLabelKind.ALTERNATIVE),
                        new TaxonomyLabel("en", "---", SkillLabelKind.ALTERNATIVE),
                        new TaxonomyLabel("en", "Java", SkillLabelKind.PREFERRED)))),
            seed(
                List.of(
                    new LocalSeed.Concept("docker", List.of(es("Docker", SkillLabelKind.LOCAL)))),
                List.of(new LocalSeed.Label(JAVA, es("JDK", SkillLabelKind.LOCAL))),
                List.of(new LocalSeed.Blocked(" R ", "una letra"))));

    assertThat(taxonomy.esco().get(JAVA))
        .containsExactly(
            es("Java", SkillLabelKind.PREFERRED),
            new TaxonomyLabel("en", "Java", SkillLabelKind.PREFERRED));
    assertThat(taxonomy.local()).containsOnlyKeys("docker");
    assertThat(taxonomy.blocked()).containsEntry("r", "una letra");
    assertThat(taxonomy.concepts()).isEqualTo(2);
    assertThat(taxonomy.labels()).isEqualTo(4);
  }

  // Una semilla mal curada detiene la importación entera, antes de escribir nada.
  @Test
  void anInconsistentSeedIsRejectedWithEveryProblem() {
    var concepts = List.of(new EscoConcept(JAVA, List.of(es("Java", SkillLabelKind.PREFERRED))));
    var bad =
        seed(
            List.of(
                new LocalSeed.Concept("Docker!", List.of(es("Docker", SkillLabelKind.LOCAL))),
                new LocalSeed.Concept("k8s", List.of(es("--", SkillLabelKind.LOCAL)))),
            List.of(
                new LocalSeed.Label(
                    EscoConcept.URI_PREFIX + "otro", es("X", SkillLabelKind.LOCAL))),
            List.of(new LocalSeed.Blocked("!!", "sin clave")));

    assertThatThrownBy(() -> SkillTaxonomy.of(concepts, bad))
        .isInstanceOfSatisfying(
            ValidationFailedException.class,
            e ->
                assertThat(e.violations())
                    .extracting(FieldViolation::code)
                    .containsExactly(
                        "INVALID_LOCAL_KEY",
                        "LOCAL_CONCEPT_WITHOUT_LABELS",
                        "UNKNOWN_CONCEPT",
                        "INVALID_BLOCK"));
    var empty = seed(List.of(), List.of(), List.of());
    assertThatThrownBy(() -> SkillTaxonomy.of(List.of(), empty))
        .isInstanceOf(ValidationFailedException.class);
  }

  @Test
  void aConceptUriOutsideEscoSkillsIsRejected() {
    assertThatThrownBy(() -> new EscoConcept("http://example.test/x", List.of()))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
