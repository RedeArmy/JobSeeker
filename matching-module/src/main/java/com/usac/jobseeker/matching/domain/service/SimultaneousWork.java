package com.usac.jobseeker.matching.domain.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.BiPredicate;
import java.util.function.ToDoubleFunction;

/**
 * Cuánto vale un tramo en que coinciden varias experiencias (ADR-0035 D53 y D54): las del mismo rol
 * o relacionadas se suman; las distintas cuentan una vez, con la que más pesa. Es el grupo de mayor
 * peso en que **todas** están relacionadas entre sí: así una cadena de parecidos no suma dos roles
 * que no se parecen, y declarar una experiencia más nunca baja el valor (control C3).
 */
final class SimultaneousWork {

  private SimultaneousWork() {}

  static <T> double value(List<T> active, ToDoubleFunction<T> weightOf, BiPredicate<T, T> related) {
    List<T> sorted =
        active.stream()
            .filter(e -> weightOf.applyAsDouble(e) > 0)
            .sorted(Comparator.comparingDouble(weightOf).reversed())
            .toList();
    double remaining = sorted.stream().mapToDouble(weightOf).sum();
    return best(sorted, 0, new ArrayList<>(), new Sums(0, remaining, 0), weightOf, related);
  }

  private record Sums(double chosen, double remaining, double best) {}

  private static <T> double best(
      List<T> sorted,
      int index,
      List<T> group,
      Sums sums,
      ToDoubleFunction<T> weightOf,
      BiPredicate<T, T> related) {
    if (sums.chosen() + sums.remaining() <= sums.best()) {
      return sums.best();
    }
    if (index == sorted.size()) {
      return sums.chosen();
    }
    T next = sorted.get(index);
    double weight = weightOf.applyAsDouble(next);
    double found = sums.best();
    if (group.stream().allMatch(member -> related.test(member, next))) {
      group.add(next);
      found =
          best(
              sorted,
              index + 1,
              group,
              new Sums(sums.chosen() + weight, sums.remaining() - weight, found),
              weightOf,
              related);
      group.remove(group.size() - 1);
    }
    return best(
        sorted,
        index + 1,
        group,
        new Sums(sums.chosen(), sums.remaining() - weight, found),
        weightOf,
        related);
  }
}
