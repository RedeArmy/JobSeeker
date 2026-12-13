package com.usac.jobseeker.job.application.usecase.searchjobpostings;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.support.CapabilityPort;
import com.usac.jobseeker.job.application.support.JobPostingStorePort;
import com.usac.jobseeker.job.domain.model.JobDetails;
import com.usac.jobseeker.job.domain.model.JobPosting;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import com.usac.jobseeker.job.domain.model.SalaryPeriod;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** La búsqueda valida, pide los vecinos y respeta el orden de la base (ADR-0023). */
class SearchJobPostingsServiceTest {

  private static final AccountId VIEWER = new AccountId(UUID.randomUUID());

  private final JobPosting first = posting("a");
  private final JobPosting second = posting("b");
  private final JobPostingId vanished = new JobPostingId(UUID.randomUUID());
  private final List<SearchJobPostingsQuery> asked = new ArrayList<>();
  private final List<List<UUID>> neighboursSent = new ArrayList<>();
  private final List<String> ranked = new ArrayList<>();
  private final List<String> outcomes = new ArrayList<>();
  private Optional<List<UUID>> neighbours = Optional.of(List.of(UUID.randomUUID()));
  private boolean candidate = true;

  private static JobPosting posting(String title) {
    return JobPosting.create(
        new JobPostingId(UUID.randomUUID()),
        new AccountId(UUID.randomUUID()),
        JobDetails.of(title, "d", null, null, null, null, null, null),
        Instant.parse("2026-11-30T10:00:00Z"));
  }

  @SuppressWarnings("unchecked")
  private static <T> T only(Class<T> type, String method, java.util.function.Supplier<Object> as) {
    return (T)
        Proxy.newProxyInstance(
            type.getClassLoader(),
            new Class<?>[] {type},
            (proxy, called, args) -> {
              if (!called.getName().equals(method)) {
                throw new UnsupportedOperationException(called.getName());
              }
              return as.get();
            });
  }

  private final SearchJobPostingsService service =
      new SearchJobPostingsService(
          (criteria, semantic, facts, hidden) -> {
            asked.add(criteria);
            neighboursSent.add(semantic);
            return new JobSearchStorePort.Hits(List.of(second.id(), vanished, first.id()), 3);
          },
          // Devuelve en otro orden que el de la búsqueda.
          only(JobPostingStorePort.class, "findAllByIds", () -> List.of(first, second)),
          only(CapabilityPort.class, "isCandidate", () -> candidate),
          text -> {
            ranked.add(text);
            return neighbours;
          },
          (useCase, outcome) -> outcomes.add(outcome),
          account -> com.usac.jobseeker.job.domain.model.CandidateFacts.NONE,
          candidate -> com.usac.jobseeker.job.application.support.HiddenPostings.NONE);

  private static SearchJobPostingsQuery query(
      String text, String country, BigDecimal salary, String currency, SalaryPeriod period) {
    return new SearchJobPostingsQuery(
        VIEWER, text, null, country, salary, currency, period, false, 0, 20);
  }

  @Test
  void theResultKeepsTheOrderOfTheSearchAndSaysItWasHybrid() {
    var result = service.execute(query("  java ", " gt ", null, "usd", SalaryPeriod.YEAR));

    assertThat(result.semantic()).isTrue();
    assertThat(result.page().content()).containsExactly(second, first);
    assertThat(result.page().totalElements()).isEqualTo(3);
    assertThat(ranked).containsExactly("java");
    assertThat(neighboursSent).containsExactly(neighbours.orElseThrow());
    // Normalizada; la moneda y el periodo sin importe no filtran.
    assertThat(asked.get(0).country()).isEqualTo("GT");
    assertThat(asked.get(0).salaryCurrency()).isNull();
    assertThat(asked.get(0).salaryPeriod()).isNull();
    assertThat(outcomes).containsExactly("hybrid");
  }

  @Test
  void withoutTextOrWithoutTheModelItIsByTextOnly() {
    assertThat(service.execute(query(" ", null, null, null, null)).semantic()).isFalse();
    assertThat(ranked).isEmpty();

    neighbours = Optional.empty();
    assertThat(service.execute(query("java", null, null, null, null)).semantic()).isFalse();
    assertThat(neighboursSent).allMatch(List::isEmpty);
    assertThat(outcomes).containsExactly("text_only", "text_only");
  }

  @Test
  void aBadCriteriaOrAnAccountThatIsNotACandidateIsRejected() {
    var noCurrency = query(null, null, BigDecimal.TEN, null, null);
    assertThatThrownBy(() -> service.execute(noCurrency))
        .isInstanceOfSatisfying(
            ValidationFailedException.class,
            e ->
                assertThat(e.violations())
                    .extracting(v -> v.field())
                    .containsExactly("salaryCurrency", "salaryPeriod"));
    var tooLong = query("x".repeat(201), "ZZ", null, null, null);
    assertThatThrownBy(() -> service.execute(tooLong))
        .isInstanceOfSatisfying(
            ValidationFailedException.class,
            e ->
                assertThat(e.violations())
                    .extracting(v -> v.field())
                    .containsExactly("q", "country"));
    var badPage =
        new SearchJobPostingsQuery(VIEWER, null, null, null, null, null, null, false, -1, 99);
    assertThatThrownBy(() -> service.execute(badPage))
        .isInstanceOf(ValidationFailedException.class);

    candidate = false;
    var any = query("java", null, null, null, null);
    assertThatThrownBy(() -> service.execute(any)).isInstanceOf(ForbiddenCapabilityException.class);
    assertThat(asked).isEmpty();
  }
}
