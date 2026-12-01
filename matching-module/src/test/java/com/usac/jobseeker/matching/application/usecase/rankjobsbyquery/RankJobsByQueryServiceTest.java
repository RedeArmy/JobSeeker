package com.usac.jobseeker.matching.application.usecase.rankjobsbyquery;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.matching.application.usecase.embedentity.EmbeddingClientPort;
import com.usac.jobseeker.matching.application.usecase.embedentity.EmbeddingRejectedException;
import com.usac.jobseeker.matching.application.usecase.embedentity.EmbeddingUnavailableException;
import com.usac.jobseeker.matching.domain.model.EmbeddableText;
import com.usac.jobseeker.matching.domain.model.EmbeddingVector;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

/** El vector de la consulta: la búsqueda nunca depende de que el modelo responda (ADR-0023). */
class RankJobsByQueryServiceTest {

  private final List<String> sent = new ArrayList<>();
  private final List<String> outcomes = new ArrayList<>();
  private final AtomicReference<Instant> now =
      new AtomicReference<>(Instant.parse("2026-11-30T10:00:00Z"));
  private final UUID job = UUID.randomUUID();
  private RuntimeException failure;
  private CountDownLatch entered;
  private CountDownLatch release;

  private final EmbeddingClientPort model =
      new EmbeddingClientPort() {
        @Override
        public String model() {
          return "modelo";
        }

        @Override
        public Embedded embed(EmbeddableText text) {
          sent.add(text.value());
          if (entered != null) {
            entered.countDown();
            await(release);
          }
          if (failure != null) {
            throw failure;
          }
          return new Embedded(EmbeddingVector.of(1f, 0f), "modelo", false);
        }
      };

  private final Clock clock =
      new Clock() {
        @Override
        public ZoneOffset getZone() {
          return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
          return this;
        }

        @Override
        public Instant instant() {
          return now.get();
        }
      };

  private final RankJobsByQueryService service =
      new RankJobsByQueryService(
          model,
          (vector, modelName, limit, floor) -> List.of(job),
          new QuerySearchPolicy(5, 0.4, 1, Duration.ofSeconds(30), 2, "Query: "),
          (useCase, outcome) -> outcomes.add(outcome),
          clock);

  private static void await(CountDownLatch latch) {
    try {
      latch.await(10, TimeUnit.SECONDS);
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
    }
  }

  private RankJobsByQueryResult search(String text) {
    return service.execute(new RankJobsByQueryQuery(text));
  }

  @Test
  void theQueryGoesToTheModelWithItsInstructionAndRedactedAndIsRemembered() {
    var first = search("java escribir a ana@example.test");
    var again = search("java escribir a ana@example.test");

    assertThat(first.available()).isTrue();
    assertThat(first.jobs()).containsExactly(job);
    assertThat(again).isEqualTo(first);
    assertThat(sent)
        .singleElement()
        .satisfies(t -> assertThat(t).startsWith("Query: java").doesNotContain("ana@example.test"));
  }

  @Test
  void theLeastUsedQueryIsForgotten() {
    search("uno");
    search("dos");
    search("tres");
    search("uno");

    assertThat(sent).hasSize(4);
  }

  @Test
  void afterAFailureTheModelIsLeftAloneForTheCooldown() {
    failure = new EmbeddingUnavailableException("sin respuesta", null);
    assertThat(search("java").available()).isFalse();
    assertThat(search("go").available()).isFalse();
    assertThat(sent).hasSize(1);

    failure = null;
    now.set(now.get().plusSeconds(31));
    assertThat(search("go").available()).isTrue();
    assertThat(outcomes).containsExactly("unavailable", "cooling_down", "ok");
  }

  @Test
  void aRejectedQueryDoesNotPauseTheOthers() {
    failure = new EmbeddingRejectedException("demasiado largo");
    assertThat(search("java").available()).isFalse();
    failure = null;

    assertThat(search("go").available()).isTrue();
    assertThat(outcomes).containsExactly("rejected", "ok");
  }

  @Test
  void whenTheModelIsAlreadyBusyTheSearchGoesOnWithoutIt() throws Exception {
    entered = new CountDownLatch(1);
    release = new CountDownLatch(1);
    Thread slow = new Thread(() -> search("lenta"));
    slow.start();
    assertThat(entered.await(10, TimeUnit.SECONDS)).isTrue();

    var second = search("otra");
    release.countDown();
    slow.join(10_000);

    assertThat(second.available()).isFalse();
    assertThat(outcomes).contains("busy", "ok");
  }
}
