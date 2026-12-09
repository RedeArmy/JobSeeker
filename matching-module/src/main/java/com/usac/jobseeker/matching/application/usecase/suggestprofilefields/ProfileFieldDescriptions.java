package com.usac.jobseeker.matching.application.usecase.suggestprofilefields;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Las descripciones fijas de cada campo del perfil, en español y en inglés: con qué se compara el
 * texto de la pregunta. Vienen de un recurso versionado, no de la base.
 *
 * @param byField el nombre del campo y sus descripciones, al menos una por campo
 */
public record ProfileFieldDescriptions(Map<String, List<String>> byField) {

  public ProfileFieldDescriptions {
    if (byField.isEmpty()) {
      throw new IllegalArgumentException("se necesita al menos un campo");
    }
    Map<String, List<String>> copy = new LinkedHashMap<>();
    byField.forEach(
        (field, texts) -> {
          if (texts.isEmpty()) {
            throw new IllegalArgumentException("el campo " + field + " no tiene descripciones");
          }
          copy.put(field, List.copyOf(texts));
        });
    byField = java.util.Collections.unmodifiableMap(copy);
  }
}
