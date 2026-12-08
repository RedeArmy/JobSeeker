package com.usac.jobseeker.matching.domain.model;

import java.util.Map;
import java.util.Optional;

/**
 * El coseno de cada experiencia del candidato con la vacante, por el *hash* de su texto embebido
 * (TD-038, `tdd/matching-module.md` §15). Una experiencia que no aparece está **pendiente**: aún
 * sin vector, por encima del tope o con la vacante sin vector; cuenta entera.
 */
public record ExperienceAffinities(Map<String, Double> byContentHash) {

  /** Ninguna afinidad conocida: todas las experiencias cuentan enteras, como en la versión 2. */
  public static final ExperienceAffinities NONE = new ExperienceAffinities(Map.of());

  public ExperienceAffinities {
    byContentHash = Map.copyOf(byContentHash);
  }

  public Optional<Double> of(String contentHash) {
    return Optional.ofNullable(byContentHash.get(contentHash));
  }
}
