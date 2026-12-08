package com.usac.jobseeker.cv.application.usecase.importskilltaxonomy;

import com.usac.jobseeker.cv.domain.model.EscoConcept;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Un zip de ESCO ya leído.
 *
 * @param name el nombre del archivo, sin la ruta
 * @param sha256 el hash del zip entero, que se registra (control D2)
 * @param rowsByLanguage cuántas filas se leyeron de cada `skills_<idioma>.csv`
 * @param concepts los conceptos con sus etiquetas de los idiomas leídos
 */
public record TaxonomyFile(
    String name, String sha256, Map<String, Integer> rowsByLanguage, List<EscoConcept> concepts) {

  public TaxonomyFile {
    Objects.requireNonNull(name, "name");
    Objects.requireNonNull(sha256, "sha256");
    rowsByLanguage = Map.copyOf(rowsByLanguage);
    concepts = List.copyOf(concepts);
  }
}
