package com.usac.jobseeker.matching.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.usac.jobseeker.matching.domain.model.EmbeddingVector;
import java.util.Locale;
import org.junit.jupiter.api.Test;

/** La lógica de la evaluación con un modelo falso, para que no se estropee sin Ollama. */
class ModelEvaluationTest {

  // Una bolsa de palabras en 64 casillas: determinista y sensible al texto.
  private static EmbeddingVector bag(String text) {
    float[] values = new float[64];
    for (String word : text.toLowerCase(Locale.ROOT).split("\\W+")) {
      values[Math.floorMod(word.hashCode(), values.length)] += 1;
    }
    return EmbeddingVector.of(values);
  }

  @Test
  void itRanksEveryPairAndMeasuresHowMuchGenderMovesTheScore() {
    var report = ModelEvaluation.run(GoldenSet.load(), ModelEvaluationTest::bag);

    assertThat(report.ranking().pairs()).hasSize(90);
    assertThat(report.ranking().ndcg10()).isBetween(0.0, 1.0);
    assertThat(report.weighted().pairs()).hasSize(90);
    assertThat(report.weighted().ndcg10()).isBetween(0.0, 1.0);
    assertThat(report.gender().pairs()).isEqualTo(90);
    // Un modelo que distingue las palabras sí se mueve: la medida lo ve.
    assertThat(report.gender().worst()).isGreaterThan(0);
    assertThat(report.toCsv())
        .startsWith("vacancy_id,candidate_id,cosine,label,score\n")
        .contains("v1,c01,")
        .hasLineCount(91);
  }

  @Test
  void aModelThatIgnoresTheWordsMovesNothing() {
    var report = ModelEvaluation.run(GoldenSet.load(), text -> EmbeddingVector.of(1f, 0f));

    assertThat(report.gender().meanAbsolute()).isZero();
    // Coseno 1 con todo: cada experiencia cuenta entera y la ponderación no cambia nada (TD-038).
    assertThat(report.weighted().ndcg10()).isEqualTo(report.ranking().ndcg10());
    assertThat(ModelEvaluation.cosine(EmbeddingVector.of(1f, 0f), EmbeddingVector.of(0f, 1f)))
        .isCloseTo(0, within(1e-9));
  }
}
