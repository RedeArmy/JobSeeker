package com.usac.jobseeker.cv.application.usecase.resolveskills;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Enlazar un lote de textos: por clave normalizada, sin ambigüedad y con la versión vigente. */
class ResolveSkillsServiceTest {

  private final UUID java = UUID.randomUUID();
  private final List<String> metrics = new ArrayList<>();
  private final List<Collection<String>> lookups = new ArrayList<>();
  private Optional<String> version = Optional.of("v1.2.1");
  private final Map<String, Set<UUID>> concepts = new HashMap<>();
  private final Set<String> blocked = new java.util.HashSet<>();

  private final ResolveSkillsService service =
      new ResolveSkillsService(
          new SkillTaxonomyLookupPort() {
            @Override
            public Optional<String> currentVersion() {
              return version;
            }

            @Override
            public Map<String, Set<UUID>> linkableConcepts(Collection<String> keys) {
              lookups.add(keys);
              return concepts;
            }

            @Override
            public Set<String> blocked(Collection<String> keys) {
              return blocked;
            }
          },
          (useCase, outcome) -> metrics.add(useCase + ":" + outcome));

  @Test
  void textsAreLinkedByTheirKeyWithTheCurrentVersionAndAreNotChanged() {
    concepts.put("java", Set.of(java));
    concepts.put("sql", Set.of(UUID.randomUUID(), UUID.randomUUID()));
    concepts.put("r", Set.of(UUID.randomUUID()));
    blocked.add("r");

    var links = service.execute(new ResolveSkillsQuery(List.of(" JAVA ", "SQL", "R", "Cobol", "")));

    assertThat(links).containsOnlyKeys(" JAVA ");
    assertThat(links.get(" JAVA ")).isEqualTo(new SkillLink(java, SkillLink.EXACT_LABEL, "v1.2.1"));
    // Una sola lectura para todo el lote, sin claves vacías ni repetidas.
    assertThat(lookups)
        .singleElement()
        .satisfies(k -> assertThat(k).containsExactly("java", "sql", "r", "cobol"));
    assertThat(metrics).containsExactly("resolve_skills:resolved");
  }

  @Test
  void withoutAnImportNothingIsLinkedNorLookedUp() {
    version = Optional.empty();
    concepts.put("java", Set.of(java));

    assertThat(service.execute(new ResolveSkillsQuery(List.of("Java")))).isEmpty();
    assertThat(service.execute(new ResolveSkillsQuery(List.of())).isEmpty()).isTrue();
    assertThat(lookups).isEmpty();
    assertThat(metrics).containsExactly("resolve_skills:skipped", "resolve_skills:skipped");
  }
}
