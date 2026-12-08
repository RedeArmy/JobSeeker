package com.usac.jobseeker.ats.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.ats.domain.model.Application;
import com.usac.jobseeker.ats.domain.model.ApplicationId;
import com.usac.jobseeker.ats.domain.model.FollowUpItem;
import com.usac.jobseeker.ats.domain.model.FollowUpQuestionType;
import com.usac.jobseeker.ats.domain.model.FollowUpRequest;
import com.usac.jobseeker.ats.infrastructure.AtsPostgres;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Las solicitudes de información y sus respuestas contra PostgreSQL 17 (ADR-0032). */
class JdbcFollowUpRepositoryTest {

  private static final Instant NOW = Instant.parse("2026-12-04T10:00:00Z");

  private final JdbcClient jdbc = JdbcClient.create(AtsPostgres.dataSource());
  private final JdbcFollowUpRepository store = new JdbcFollowUpRepository(jdbc);
  private final JdbcApplicationRepository applications = new JdbcApplicationRepository(jdbc);
  private final AtsPostgres.Parties parties = AtsPostgres.parties(jdbc);

  private ApplicationId applied() {
    var submission =
        Application.submit(
            new ApplicationId(UUID.randomUUID()),
            parties.profile(),
            new AccountId(parties.account()),
            parties.job(),
            parties.cvFile(),
            UUID.randomUUID(),
            NOW);
    applications.insertIfNoneOpen(submission.application(), submission.change());
    return submission.application().id();
  }

  private FollowUpRequest request(ApplicationId application) {
    return FollowUpRequest.create(
        UUID.randomUUID(),
        application,
        new AccountId(parties.account()),
        List.of(
            new FollowUpRequest.ItemDraft(
                "¿Cuándo empiezas?", FollowUpQuestionType.TEXT, true, null),
            new FollowUpRequest.ItemDraft(
                "¿Qué turnos?",
                FollowUpQuestionType.MULTIPLE_CHOICE,
                false,
                List.of("día", "noche")),
            new FollowUpRequest.ItemDraft("¿Años?", FollowUpQuestionType.NUMBER, false, null)),
        NOW);
  }

  @Test
  void aRequestRoundTripsAndIsAnsweredOnlyOnce() {
    ApplicationId application = applied();
    FollowUpRequest request = request(application);
    store.insert(request);

    assertThat(store.findById(request.id())).contains(request);
    assertThat(store.countPending(application)).isOne();

    FollowUpRequest answered =
        request.answer(Map.of(0, List.of("en enero"), 1, List.of("noche")), NOW.plusSeconds(60));
    assertThat(store.saveAnswersIfPending(answered)).isTrue();
    assertThat(store.saveAnswersIfPending(answered)).isFalse();

    FollowUpRequest read = store.findById(request.id()).orElseThrow();
    assertThat(read.status()).isEqualTo(FollowUpRequest.Status.ANSWERED);
    assertThat(read.respondedAt()).isEqualTo(NOW.plusSeconds(60));
    assertThat(read.items())
        .extracting(FollowUpItem::answer)
        .containsExactly(List.of("en enero"), List.of("noche"), List.of());
    assertThat(read.items().get(2).answeredAt()).isNull();
    assertThat(store.countPending(application)).isZero();
  }

  @Test
  void theRequestsOfAnApplicationAreListedOldestFirst() {
    ApplicationId application = applied();
    FollowUpRequest first = request(application);
    FollowUpRequest second =
        new FollowUpRequest(
            UUID.randomUUID(),
            application,
            first.requestedBy(),
            FollowUpRequest.Status.PENDING,
            first.items(),
            NOW.plusSeconds(1),
            null);
    store.insert(second);
    store.insert(first);

    assertThat(store.findByApplication(application))
        .extracting(FollowUpRequest::id)
        .containsExactly(first.id(), second.id());
    assertThat(store.findByApplication(applied())).isEmpty();
  }

  // BR-DATA-05: al anonimizar se vacían las respuestas y se conservan preguntas, estado y fechas.
  @Test
  void erasingTheAnswersOfAnAccountKeepsTheQuestionsAndTheStatus() {
    ApplicationId application = applied();
    FollowUpRequest request = request(application);
    store.insert(request);
    store.saveAnswersIfPending(request.answer(Map.of(0, List.of("pronto")), NOW));

    assertThat(store.eraseAnswersOf(new AccountId(parties.account()))).isOne();
    assertThat(store.eraseAnswersOf(new AccountId(parties.account()))).isZero();

    FollowUpRequest read = store.findById(request.id()).orElseThrow();
    assertThat(read.status()).isEqualTo(FollowUpRequest.Status.ANSWERED);
    assertThat(read.items()).allSatisfy(i -> assertThat(i.answer()).isEmpty());
    assertThat(read.items().get(0).prompt()).isEqualTo("¿Cuándo empiezas?");
  }
}
