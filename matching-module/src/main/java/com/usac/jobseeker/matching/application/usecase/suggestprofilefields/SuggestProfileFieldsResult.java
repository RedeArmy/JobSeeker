package com.usac.jobseeker.matching.application.usecase.suggestprofilefields;

import java.util.List;

/**
 * @param available falso si el modelo no respondió: no hay sugerencia y se vincula a mano
 * @param fields del más parecido al menos, solo los que pasan el umbral
 */
public record SuggestProfileFieldsResult(boolean available, List<Nearest> fields) {

  public SuggestProfileFieldsResult {
    fields = List.copyOf(fields);
  }

  static SuggestProfileFieldsResult unavailable() {
    return new SuggestProfileFieldsResult(false, List.of());
  }

  /**
   * @param field el nombre del campo, tal como lo define `job`
   * @param similarity el mayor coseno con sus descripciones; ordena, no es una probabilidad
   */
  public record Nearest(String field, double similarity) {}
}
