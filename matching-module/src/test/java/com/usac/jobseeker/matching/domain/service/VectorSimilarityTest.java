package com.usac.jobseeker.matching.domain.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.usac.jobseeker.matching.domain.model.EmbeddingVector;
import org.junit.jupiter.api.Test;

class VectorSimilarityTest {

  @Test
  void theCosineIgnoresLengthAndRejectsMixedModels() {
    assertThat(VectorSimilarity.cosine(EmbeddingVector.of(1, 0), EmbeddingVector.of(3, 0)))
        .isCloseTo(1.0, within(1e-9));
    assertThat(VectorSimilarity.cosine(EmbeddingVector.of(1, 0), EmbeddingVector.of(0, 2)))
        .isCloseTo(0.0, within(1e-9));
    assertThat(VectorSimilarity.cosine(EmbeddingVector.of(1, 1), EmbeddingVector.of(-1, -1)))
        .isCloseTo(-1.0, within(1e-9));
    assertThat(VectorSimilarity.cosine(EmbeddingVector.of(0, 0), EmbeddingVector.of(1, 0)))
        .isZero();
    var two = EmbeddingVector.of(1, 0);
    var three = EmbeddingVector.of(1, 0, 0);
    assertThatThrownBy(() -> VectorSimilarity.cosine(two, three))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
