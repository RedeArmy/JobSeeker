package com.usac.jobseeker.job.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.job.application.support.JobPostingView;
import com.usac.jobseeker.job.application.usecase.listjobpostings.JobPostingPage;
import com.usac.jobseeker.job.application.usecase.listjobpostings.ListJobPostingsQuery;
import com.usac.jobseeker.job.application.usecase.listjobpostings.ListJobPostingsQuery.Scope;
import com.usac.jobseeker.job.application.usecase.listjobpostings.ListJobPostingsService;
import com.usac.jobseeker.job.domain.model.JobPosting;
import com.usac.jobseeker.job.domain.model.JobStatus;
import org.junit.jupiter.api.Test;

/** Cada listado con su capacidad y su filtro (BR-JOB-11, BR-ACCT-04 y 05). */
class ListJobPostingsTest {

  private final JobFixture f = new JobFixture();
  private final ListJobPostingsService list =
      new ListJobPostingsService(
          f.store,
          f.capabilities,
          (u, o) -> f.metrics.add(u + ":" + o),
          f.successions,
          f.store.eligibility,
          f.store.hiding);

  @Test
  void theOwnListingHasDraftsAndClosedButNotDeletedAndCountsThem() {
    JobPostingView draft = f.draft();
    JobPostingView closed = JobStates.closed(f);
    JobStates.transition(f, f.draft(), JobStatus.DELETED);

    JobPostingPage page = list.execute(new ListJobPostingsQuery(f.owner, Scope.MINE, 0, 10));

    assertThat(page.content())
        .extracting(JobPosting::id)
        .containsExactlyInAnyOrder(draft.posting().id(), closed.posting().id());
    assertThat(page.totalElements()).isEqualTo(2);
    assertThat(page.ownedByViewer()).isTrue();
    assertThat(f.metrics).contains("list_job_postings:mine");
  }

  @Test
  void theOpenListingShowsPublishedAndClosedOfOthersOnly() {
    f.capabilities.candidates.add(f.stranger);
    JobPostingView published = JobStates.published(f);
    JobPostingView closed = JobStates.closed(f);
    f.draft();
    JobStates.archived(f);

    JobPostingPage page = list.execute(new ListJobPostingsQuery(f.stranger, Scope.OPEN, 0, 10));

    assertThat(page.content())
        .extracting(JobPosting::id)
        .containsExactly(published.posting().id(), closed.posting().id());
    assertThat(page.ownedByViewer()).isFalse();
    assertThat(f.metrics).contains("list_job_postings:open");
  }

  // BR-ACCT-05: una cuenta con las dos capacidades no ve sus vacantes en el listado general.
  @Test
  void aDualRoleAccountDoesNotSeeItsOwnPostingsInTheOpenListing() {
    f.capabilities.candidates.add(f.owner);
    JobStates.published(f);

    assertThat(list.execute(new ListJobPostingsQuery(f.owner, Scope.OPEN, 0, 10)).content())
        .isEmpty();
  }

  @Test
  void eachListingNeedsItsOwnCapability() {
    var open = new ListJobPostingsQuery(f.owner, Scope.OPEN, 0, 10);
    // Las dos cuentas del fixture son reclutadoras; esta no tiene ninguna capacidad.
    var mine =
        new ListJobPostingsQuery(
            new com.usac.jobseeker.common.domain.model.AccountId(java.util.UUID.randomUUID()),
            Scope.MINE,
            0,
            10);

    assertThatThrownBy(() -> list.execute(open)).isInstanceOf(ForbiddenCapabilityException.class);
    assertThatThrownBy(() -> list.execute(mine)).isInstanceOf(ForbiddenCapabilityException.class);
    assertThat(f.metrics)
        .containsExactly("list_job_postings:forbidden", "list_job_postings:forbidden");
  }

  @Test
  void aPageBeyondTheEndIsEmptyButKeepsTheTotal() {
    f.draft();

    JobPostingPage page = list.execute(new ListJobPostingsQuery(f.owner, Scope.MINE, 3, 10));

    assertThat(page.content()).isEmpty();
    assertThat(page.totalElements()).isOne();
    assertThat(page.page()).isEqualTo(3);
  }

  @Test
  void pageAndSizeOutOfRangeAreRejectedTogether() {
    assertThatThrownBy(() -> new ListJobPostingsQuery(f.owner, Scope.MINE, -1, 51))
        .isInstanceOfSatisfying(
            ValidationFailedException.class,
            e ->
                assertThat(e.violations())
                    .extracting(v -> v.field())
                    .containsExactly("page", "size"));
    assertThat(new ListJobPostingsQuery(f.owner, Scope.MINE, 100_000, 50).offset())
        .isEqualTo(5_000_000L);
  }
}
