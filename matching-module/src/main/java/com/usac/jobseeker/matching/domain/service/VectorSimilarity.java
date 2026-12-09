package com.usac.jobseeker.matching.domain.service;

import com.usac.jobseeker.matching.domain.model.EmbeddingVector;

/**
 * El coseno entre dos vectores calculado en memoria. Los vecinos de la base los calcula pgvector;
 * este es para conjuntos pequeños que no se guardan, como las descripciones de los campos del
 * perfil (BR-APPQ-04).
 */
public final class VectorSimilarity {

  private VectorSimilarity() {}

  /**
   * @return de -1 a 1; 0 si uno de los dos es nulo (todo ceros)
   * @throws IllegalArgumentException si las dimensiones no coinciden: vienen de modelos distintos
   */
  public static double cosine(EmbeddingVector a, EmbeddingVector b) {
    float[] x = a.values();
    float[] y = b.values();
    if (x.length != y.length) {
      throw new IllegalArgumentException("los vectores tienen dimensiones distintas");
    }
    double dot = 0;
    double normX = 0;
    double normY = 0;
    for (int i = 0; i < x.length; i++) {
      dot += (double) x[i] * y[i];
      normX += (double) x[i] * x[i];
      normY += (double) y[i] * y[i];
    }
    return normX == 0 || normY == 0 ? 0 : dot / (Math.sqrt(normX) * Math.sqrt(normY));
  }
}
