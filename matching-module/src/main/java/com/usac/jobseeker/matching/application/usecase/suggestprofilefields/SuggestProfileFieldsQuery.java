package com.usac.jobseeker.matching.application.usecase.suggestprofilefields;

import java.util.Objects;

/** El texto de una pregunta de postulación, escrito por el reclutador (BR-APPQ-04). */
public record SuggestProfileFieldsQuery(String text) {

  public SuggestProfileFieldsQuery {
    Objects.requireNonNull(text, "text");
  }
}
