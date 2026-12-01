package com.usac.jobseeker.matching.evaluation;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.matching.domain.model.EmbeddableText;
import com.usac.jobseeker.matching.infrastructure.adapter.out.ai.OllamaEmbeddingClient;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/**
 * El arnés con el modelo real (workflow `matching-eval`). Solo corre con `-Deval.ollama.url`. Falla
 * si el género de las palabras mueve el puntaje medio más de un punto (NFR-FAIR-01); el orden se
 * informa y se deja en un CSV para `matching_eval.py`.
 */
@EnabledIfSystemProperty(named = "eval.ollama.url", matches = "http.*")
class RealModelEvaluationTest {

  private static final double MAX_MEAN_DELTA = 1.0;

  @Test
  void theGoldenSetWithTheRealModel() throws IOException {
    String model = System.getProperty("eval.model", "qwen3-embedding:0.6b");
    var client =
        new OllamaEmbeddingClient(
            HttpClient.newHttpClient(),
            URI.create(System.getProperty("eval.ollama.url")),
            model,
            Integer.getInteger("eval.dimensions", 1024),
            8192,
            "30m",
            Duration.ofMinutes(5));

    var report =
        ModelEvaluation.run(
            GoldenSet.load(), text -> client.embed(EmbeddableText.of(text)).vector());

    Path out = Path.of("target", "evaluation");
    Files.createDirectories(out);
    Files.writeString(out.resolve("pairs.csv"), report.toCsv(), StandardCharsets.UTF_8);
    String summary =
        String.format(
            "modelo=%s NDCG@10=%.4f P@3=%.4f género: media=%.3f peor=%.3f puntos (%d pares)",
            model,
            report.ranking().ndcg10(),
            report.ranking().precision3(),
            report.gender().meanAbsolute(),
            report.gender().worst(),
            report.gender().pairs());
    Files.writeString(out.resolve("summary.txt"), summary + "\n", StandardCharsets.UTF_8);
    System.out.println(summary);

    assertThat(report.gender().meanAbsolute())
        .as("diferencia media por género, en puntos")
        .isLessThanOrEqualTo(MAX_MEAN_DELTA);
  }
}
