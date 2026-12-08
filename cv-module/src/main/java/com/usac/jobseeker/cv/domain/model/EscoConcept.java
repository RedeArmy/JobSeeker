package com.usac.jobseeker.cv.domain.model;

import java.util.List;
import java.util.Objects;

/**
 * Un concepto de ESCO con sus etiquetas en los idiomas leídos de un archivo. El mismo concepto
 * llega una vez por idioma y {@link SkillTaxonomy} los une por URI.
 */
public record EscoConcept(String uri, List<TaxonomyLabel> labels) {

  /** Las URI de habilidades de ESCO; otra es un archivo que no es el esperado. */
  public static final String URI_PREFIX = "http://data.europa.eu/esco/skill/";

  public EscoConcept {
    Objects.requireNonNull(uri, "uri");
    if (!uri.startsWith(URI_PREFIX)) {
      throw new IllegalArgumentException("la URI no es de una habilidad de ESCO");
    }
    labels = List.copyOf(labels);
  }
}
