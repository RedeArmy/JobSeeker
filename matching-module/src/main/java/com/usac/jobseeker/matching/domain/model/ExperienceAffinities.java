package com.usac.jobseeker.matching.domain.model;

import java.util.Map;
import java.util.Optional;

/**
 * El coseno de cada experiencia del candidato con la vacante, por el *hash* de su texto embebido
 * (TD-038, `tdd/matching-module.md` §15). Una experiencia que no aparece está **pendiente**: aún
 * sin vector, por encima del tope o con la vacante sin vector; cuenta entera.
 */
public record ExperienceAffinities(
    Map<String, Double> byContentHash, Map<String, Double> betweenExperiences) {

  /** Ninguna afinidad conocida: todas las experiencias cuentan enteras, como en la versión 2. */
  public static final ExperienceAffinities NONE = new ExperienceAffinities(Map.of());

  public ExperienceAffinities {
    byContentHash = Map.copyOf(byContentHash);
    betweenExperiences = Map.copyOf(betweenExperiences);
  }

  /** Sin cosenos entre experiencias: los puestos simultáneos cuentan una vez. */
  public ExperienceAffinities(Map<String, Double> byContentHash) {
    this(byContentHash, Map.of());
  }

  /** La clave de un par de experiencias, igual en cualquier orden. */
  public static String pair(String first, String second) {
    return first.compareTo(second) <= 0 ? first + '|' + second : second + '|' + first;
  }

  /** El coseno entre dos experiencias; el mismo texto es el mismo rol (D53). */
  public Optional<Double> between(String first, String second) {
    return first.equals(second)
        ? Optional.of(1.0)
        : Optional.ofNullable(betweenExperiences.get(pair(first, second)));
  }

  public Optional<Double> of(String contentHash) {
    return Optional.ofNullable(byContentHash.get(contentHash));
  }
}
