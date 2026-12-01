package com.usac.jobseeker.matching.application.usecase.rankjobsbyquery;

import java.util.Objects;

/** El texto que alguien está buscando (ADR-0023). */
public record RankJobsByQueryQuery(String text) {
  public RankJobsByQueryQuery {
    Objects.requireNonNull(text, "text");
  }
}
