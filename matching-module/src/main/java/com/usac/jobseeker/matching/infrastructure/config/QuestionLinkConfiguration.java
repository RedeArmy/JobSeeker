package com.usac.jobseeker.matching.infrastructure.config;

import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.matching.application.usecase.suggestprofilefields.ProfileFieldDescriptions;
import com.usac.jobseeker.matching.application.usecase.suggestprofilefields.QuestionLinkPolicy;
import com.usac.jobseeker.matching.application.usecase.suggestprofilefields.SuggestProfileFieldsService;
import com.usac.jobseeker.matching.application.usecase.suggestprofilefields.SuggestProfileFieldsUseCase;
import com.usac.jobseeker.matching.infrastructure.adapter.out.ai.OllamaEmbeddingClient;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;

/** La sugerencia del vínculo de una pregunta de postulación (BR-APPQ-04, TDD de job §10.9). */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(QuestionLinkProperties.class)
class QuestionLinkConfiguration {

  static final String RESOURCE = "question-link/profile-fields.tsv";

  // Su propio cliente: el límite de tiempo es el de un reclutador esperando, no el del cálculo
  // de los vectores guardados ni el de la búsqueda.
  @Bean
  SuggestProfileFieldsUseCase suggestProfileFieldsUseCase(
      MatchingProperties properties, QuestionLinkProperties link, UseCaseMetricsPort metrics) {
    MatchingProperties.Embedding e = properties.embedding();
    return new SuggestProfileFieldsService(
        new OllamaEmbeddingClient(
            HttpClient.newBuilder().connectTimeout(link.timeout()).build(),
            URI.create("http://" + e.host() + ":" + e.port()),
            e.model(),
            e.dimensions(),
            e.numContext(),
            e.keepAlive(),
            link.timeout()),
        descriptions(),
        new QuestionLinkPolicy(
            link.maxSuggestions(),
            link.minSimilarity(),
            link.maxConcurrent(),
            link.cooldown(),
            link.instruction()),
        metrics,
        Clock.systemUTC());
  }

  /** Lee el recurso versionado: `campo<TAB>descripción`; `#` empieza un comentario. */
  static ProfileFieldDescriptions descriptions() {
    Map<String, List<String>> byField = new LinkedHashMap<>();
    try (var reader =
        new BufferedReader(
            new InputStreamReader(
                new ClassPathResource(RESOURCE).getInputStream(), StandardCharsets.UTF_8))) {
      reader
          .lines()
          .map(String::strip)
          .filter(line -> !line.isEmpty() && !line.startsWith("#"))
          .forEach(
              line -> {
                String[] parts = line.split("\t", 2);
                if (parts.length < 2 || parts[1].isBlank()) {
                  throw new IllegalStateException("línea sin descripción en " + RESOURCE);
                }
                byField
                    .computeIfAbsent(parts[0].strip(), k -> new ArrayList<>())
                    .add(parts[1].strip());
              });
    } catch (IOException failure) {
      throw new UncheckedIOException("no se pudo leer " + RESOURCE, failure);
    }
    return new ProfileFieldDescriptions(byField);
  }
}
