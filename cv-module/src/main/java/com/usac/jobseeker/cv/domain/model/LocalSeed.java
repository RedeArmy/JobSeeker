package com.usac.jobseeker.cv.domain.model;

import java.util.List;
import java.util.Objects;

/**
 * Lo que JobSeeker añade a ESCO, versionado en el repositorio y aplicado por el importador
 * (`tdd/cv-module.md` §10.9). Todo lo de aquí es «versión modificada» en el sentido de la licencia
 * de ESCO, y queda marcado como `LOCAL`.
 *
 * @param sha256 el hash del archivo de la semilla, que se registra con cada importación (D2)
 * @param concepts habilidades que ESCO no tiene, con una clave estable
 * @param labels etiquetas extra sobre conceptos de ESCO
 * @param blocked claves que nunca se enlazan por etiqueta exacta
 */
public record LocalSeed(
    String sha256, List<Concept> concepts, List<Label> labels, List<Blocked> blocked) {

  public LocalSeed {
    Objects.requireNonNull(sha256, "sha256");
    concepts = List.copyOf(concepts);
    labels = List.copyOf(labels);
    blocked = List.copyOf(blocked);
  }

  /** Una habilidad local y sus etiquetas. */
  public record Concept(String key, List<TaxonomyLabel> labels) {
    public Concept {
      Objects.requireNonNull(key, "key");
      labels = List.copyOf(labels);
    }
  }

  /** Una etiqueta local sobre un concepto de ESCO, por su URI. */
  public record Label(String escoUri, TaxonomyLabel label) {
    public Label {
      Objects.requireNonNull(escoUri, "escoUri");
      Objects.requireNonNull(label, "label");
    }
  }

  /** Una clave que nunca enlaza, y por qué. */
  public record Blocked(String key, String reason) {
    public Blocked {
      Objects.requireNonNull(key, "key");
      Objects.requireNonNull(reason, "reason");
    }
  }
}
