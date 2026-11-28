package com.usac.jobseeker.job.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.usecase.listjobpostings.JobPostingPage;
import com.usac.jobseeker.job.application.usecase.listjobpostings.ListJobPostingsQuery;
import com.usac.jobseeker.job.domain.model.Initiator;
import com.usac.jobseeker.job.domain.model.JobDetails;
import com.usac.jobseeker.job.domain.model.JobPosting;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import com.usac.jobseeker.job.domain.model.JobStatus;
import com.usac.jobseeker.job.domain.model.RecruitingStage;
import com.usac.jobseeker.job.domain.model.SalaryPeriod;
import com.usac.jobseeker.job.domain.model.WorkModality;
import java.math.BigDecimal;
import java.security.Principal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** El listado solo traduce: el `scope`, la página y qué campos de gestión se exponen. */
class JobPostingListControllerTest {

  private static final Instant NOW = Instant.parse("2026-11-24T10:00:00Z");

  private final UUID caller = UUID.randomUUID();
  private final List<Object> received = new ArrayList<>();

  private final JobPostingListController lists =
      new JobPostingListController(
          query -> {
            received.add(query);
            JobPosting posting =
                JobPosting.create(
                        new JobPostingId(UUID.randomUUID()),
                        new AccountId(caller),
                        JobDetails.of(
                            "Backend",
                            "Servicios",
                            WorkModality.HYBRID,
                            "GT",
                            new BigDecimal("3000"),
                            new BigDecimal("4500"),
                            "USD",
                            SalaryPeriod.MONTH),
                        NOW)
                    .transition(JobStatus.PUBLISHED, Initiator.OWNER, true, NOW.plusSeconds(5));
            return new JobPostingPage(
                List.of(posting),
                query.page(),
                query.size(),
                21,
                query.scope() == ListJobPostingsQuery.Scope.MINE);
          });

  private static Principal principal(UUID id) {
    return id::toString;
  }

  // ---- listar ----

  @Test
  void theOpenListingIsTheDefaultAndCarriesNoManagementFields() {
    var page = lists.listPostings(principal(caller), "OPEN", 1, 20);

    assertThat(page.page()).isEqualTo(1);
    assertThat(page.size()).isEqualTo(20);
    assertThat(page.totalElements()).isEqualTo(21);
    assertThat(page.content())
        .singleElement()
        .satisfies(
            item -> {
              assertThat(item.title()).isEqualTo("Backend");
              assertThat(item.status()).isEqualTo(JobStatus.PUBLISHED);
              assertThat(item.salary().currency()).isEqualTo("USD");
              assertThat(item.recruitingStage()).isNull();
              assertThat(item.updatedAt()).isNull();
            });
    assertThat(received.get(0))
        .isInstanceOfSatisfying(
            ListJobPostingsQuery.class,
            query -> {
              assertThat(query.viewer().value()).isEqualTo(caller);
              assertThat(query.scope()).isEqualTo(ListJobPostingsQuery.Scope.OPEN);
            });
  }

  @Test
  void theOwnListingShowsTheManagementFieldsAndAcceptsAnyCase() {
    var item = lists.listPostings(principal(caller), " mine ", 0, 5).content().get(0);

    assertThat(item.recruitingStage()).isEqualTo(RecruitingStage.HIRING);
    assertThat(item.updatedAt()).isNotNull();
  }

  @Test
  void anUnknownScopeIsAValidationErrorOnItsField() {
    assertThatThrownBy(() -> lists.listPostings(principal(caller), "ALL", 0, 20))
        .isInstanceOfSatisfying(
            ValidationFailedException.class,
            e -> assertThat(e.violations()).extracting(v -> v.field()).containsExactly("scope"));
  }
}
