package com.usac.jobseeker.tracker.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.tracker.application.support.CandidateApplicationsPort;
import com.usac.jobseeker.tracker.application.support.MyApplications;
import com.usac.jobseeker.tracker.application.support.PostingSummariesPort;
import com.usac.jobseeker.tracker.application.usecase.getmyapplication.GetMyApplicationQuery;
import com.usac.jobseeker.tracker.application.usecase.getmyapplication.GetMyApplicationService;
import com.usac.jobseeker.tracker.application.usecase.listmyapplications.ListMyApplicationsQuery;
import com.usac.jobseeker.tracker.application.usecase.listmyapplications.ListMyApplicationsService;
import com.usac.jobseeker.tracker.application.usecase.listmyapplications.MyApplication;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** El tracker: compone las postulaciones de `ats` con las vacantes de `job` (TDD §4.2). */
class MyApplicationsTest {

  private static final Instant AT = Instant.parse("2026-11-28T10:00:00Z");

  private final AccountId candidate = new AccountId(UUID.randomUUID());
  private final UUID openJob = UUID.randomUUID();
  private final UUID deletedJob = UUID.randomUUID();
  private final List<CandidateApplicationsPort.Tracked> stored = new ArrayList<>();
  private final List<Collection<UUID>> postingReads = new ArrayList<>();
  private final List<String> metrics = new ArrayList<>();
  private boolean isCandidate = true;

  private final MyApplications mine =
      new MyApplications(
          account -> isCandidate,
          new StoredApplications(),
          ids -> {
            postingReads.add(ids);
            return Map.of(
                openJob,
                new PostingSummariesPort.Summary("Backend", "PUBLISHED"),
                deletedJob,
                new PostingSummariesPort.Summary("Frontend", "DELETED"));
          });
  private final List<int[]> reads = new ArrayList<>();

  /** Lo que `ats` devolvería: el almacén en su orden, con límite y desplazamiento. */
  private final class StoredApplications implements CandidateApplicationsPort {
    @Override
    public Slice of(AccountId account, int limit, int offset) {
      reads.add(new int[] {limit, offset});
      return new Slice(stored.stream().skip(offset).limit(limit).toList(), stored.size());
    }

    @Override
    public Optional<Tracked> one(AccountId account, UUID applicationId) {
      return stored.stream().filter(a -> a.applicationId().equals(applicationId)).findFirst();
    }
  }

  private final ListMyApplicationsService list =
      new ListMyApplicationsService(mine, (u, o) -> metrics.add(o));
  private final GetMyApplicationService get =
      new GetMyApplicationService(mine, (u, o) -> metrics.add(o));

  private UUID tracked(UUID job, String status) {
    UUID id = UUID.randomUUID();
    stored.add(
        new CandidateApplicationsPort.Tracked(
            id,
            job,
            status,
            "NEW",
            1,
            AT,
            AT,
            List.of(
                new CandidateApplicationsPort.Change(
                    null, null, "ACTIVE", "NEW", "CANDIDATE", AT))));
    return id;
  }

  // BR-JOB-09: la postulación a una vacante eliminada sigue en la lista, con la vacante marcada.
  @Test
  void eachApplicationComesWithItsPostingEvenADeletedOne() {
    tracked(openJob, "ACTIVE");
    tracked(deletedJob, "ACTIVE");

    List<MyApplication> result = list.execute(ListMyApplicationsQuery.first(candidate)).items();

    assertThat(result).extracting(MyApplication::jobTitle).containsExactly("Backend", "Frontend");
    assertThat(result).extracting(MyApplication::jobStatus).containsExactly("PUBLISHED", "DELETED");
    assertThat(result.get(0).history()).hasSize(1);
    assertThat(postingReads).as("una sola lectura de vacantes").hasSize(1);
    assertThat(metrics).containsExactly("found");
  }

  // TD-080: la segunda página sigue a la primera y el total es el de todas, no el de la página.
  @Test
  void aPageContinuesWhereTheLastEndedAndKnowsIfThereIsANextOne() {
    for (int i = 0; i < 5; i++) {
      tracked(openJob, "ACTIVE");
    }

    var first = list.execute(new ListMyApplicationsQuery(candidate, 0, 2));
    var last = list.execute(new ListMyApplicationsQuery(candidate, 2, 2));

    assertThat(first.items()).hasSize(2);
    assertThat(first.hasNext()).isTrue();
    assertThat(last.items()).hasSize(1);
    assertThat(last.hasNext()).isFalse();
    assertThat(first.totalElements()).isEqualTo(5);
    assertThat(reads).containsExactly(new int[] {2, 0}, new int[] {2, 4});
    assertThat(last.items().getFirst().applicationId()).isEqualTo(stored.getLast().applicationId());
  }

  @Test
  void anExactFullPageHasNoNextOne() {
    tracked(openJob, "ACTIVE");
    tracked(openJob, "ACTIVE");

    assertThat(list.execute(new ListMyApplicationsQuery(candidate, 0, 2)).hasNext()).isFalse();
  }

  @Test
  void anOutOfRangePageOrSizeIsRejected() {
    assertThatThrownBy(() -> new ListMyApplicationsQuery(candidate, -1, 20))
        .isInstanceOf(ValidationFailedException.class);
    assertThatThrownBy(() -> new ListMyApplicationsQuery(candidate, 0, 0))
        .isInstanceOf(ValidationFailedException.class);
    assertThatThrownBy(() -> new ListMyApplicationsQuery(candidate, 0, 101))
        .isInstanceOf(ValidationFailedException.class);
    assertThatThrownBy(
            () -> new ListMyApplicationsQuery(candidate, ListMyApplicationsQuery.MAX_PAGE + 1, 20))
        .isInstanceOf(ValidationFailedException.class);
  }

  // TD-080: el detalle no depende de la página en que caiga la postulación.
  @Test
  void theDetailOfAnOldApplicationIsFoundEvenIfItIsFarFromTheFirstPage() {
    UUID oldest = tracked(openJob, "ACTIVE");
    for (int i = 0; i < 30; i++) {
      tracked(openJob, "ACTIVE");
    }

    assertThat(get.execute(new GetMyApplicationQuery(candidate, oldest)).applicationId())
        .isEqualTo(oldest);
    assertThat(reads).as("el detalle no recorre la lista").isEmpty();
  }

  @Test
  void withoutApplicationsJobIsNotAsked() {
    assertThat(list.execute(ListMyApplicationsQuery.first(candidate)).items()).isEmpty();
    assertThat(postingReads).isEmpty();
    assertThat(metrics).containsExactly("empty");
  }

  @Test
  void theDetailIsOneOfTheOwnAndAnythingElseDoesNotExist() {
    UUID id = tracked(openJob, "WITHDRAWN");

    assertThat(get.execute(new GetMyApplicationQuery(candidate, id)).status())
        .isEqualTo("WITHDRAWN");
    GetMyApplicationQuery other = new GetMyApplicationQuery(candidate, UUID.randomUUID());
    assertThatThrownBy(() -> get.execute(other)).isInstanceOf(NotFoundException.class);
    assertThat(metrics).containsExactly("found", "not_found");
  }

  @Test
  void withoutTheCandidateCapabilityNothingIsRead() {
    tracked(openJob, "ACTIVE");
    isCandidate = false;
    ListMyApplicationsQuery query = ListMyApplicationsQuery.first(candidate);

    assertThatThrownBy(() -> list.execute(query)).isInstanceOf(ForbiddenCapabilityException.class);
    assertThat(postingReads).isEmpty();
    assertThat(metrics).containsExactly("forbidden");
  }

  @Test
  void theDetailAlsoNeedsTheCandidateCapability() {
    UUID id = tracked(openJob, "ACTIVE");
    isCandidate = false;
    GetMyApplicationQuery query = new GetMyApplicationQuery(candidate, id);

    assertThatThrownBy(() -> get.execute(query)).isInstanceOf(ForbiddenCapabilityException.class);
    assertThat(metrics).containsExactly("forbidden");
  }
}
