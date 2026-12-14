package com.usac.jobseeker.matching.domain.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;
import java.util.function.BiPredicate;
import org.junit.jupiter.api.Test;

/** Cuánto vale un tramo con varios puestos a la vez (ADR-0035 D53 y D54). */
class SimultaneousWorkTest {

  private static BiPredicate<String, String> relatedPairs(String... pairs) {
    Set<String> known = Set.of(pairs);
    return (a, b) -> known.contains(a + b) || known.contains(b + a);
  }

  private static double value(List<String> active, BiPredicate<String, String> related) {
    // A pesa 1, B 0,8, C 0,6 y D nada.
    return SimultaneousWork.value(
        active,
        e ->
            switch (e) {
              case "A" -> 1.0;
              case "B" -> 0.8;
              case "C" -> 0.6;
              default -> 0.0;
            },
        related);
  }

  @Test
  void distinctRolesCountOnceAndRelatedOnesAdd() {
    assertThat(value(List.of("A", "B"), relatedPairs())).isEqualTo(1.0);
    assertThat(value(List.of("A", "B"), relatedPairs("AB"))).isEqualTo(1.8);
    assertThat(value(List.of(), relatedPairs())).isZero();
  }

  @Test
  void aChainDoesNotAddRolesThatAreNotAlikeAndTheHeaviestGroupWins() {
    assertThat(value(List.of("A", "B", "C"), relatedPairs("AB", "BC"))).isEqualTo(1.8);
    // B y C juntos pesan más que A sola.
    assertThat(value(List.of("A", "B", "C", "D"), relatedPairs("BC", "AD"))).isEqualTo(1.4);
  }

  @Test
  void oneMoreExperienceNeverLowersTheValue() {
    BiPredicate<String, String> related = relatedPairs("BC", "AC");
    assertThat(value(List.of("A", "B", "C"), related))
        .isGreaterThanOrEqualTo(value(List.of("B", "C"), related));
  }
}
