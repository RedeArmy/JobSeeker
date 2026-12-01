package com.usac.jobseeker.job.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.job.application.usecase.listjobpostings.JobPostingPage;
import com.usac.jobseeker.job.application.usecase.searchjobpostings.SearchJobPostingsQuery;
import com.usac.jobseeker.job.application.usecase.searchjobpostings.SearchJobPostingsResult;
import java.security.Principal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** La API de búsqueda solo traduce: quién busca sale del token y hay valores por defecto. */
class JobSearchControllerTest {

  private final UUID caller = UUID.randomUUID();
  private final Principal principal = caller::toString;
  private final List<SearchJobPostingsQuery> asked = new ArrayList<>();
  private final JobSearchController controller =
      new JobSearchController(
          query -> {
            asked.add(query);
            return new SearchJobPostingsResult(
                new JobPostingPage(List.of(), query.page(), query.size(), 7, false), true);
          });

  @Test
  void withoutPagingOrFlagsItAsksForTheFirstPageOfEverything() {
    var response =
        controller.search(
            principal,
            new JobSearchController.Params("java", null, null, null, null, null, null, null, null));

    assertThat(asked)
        .singleElement()
        .satisfies(
            q -> {
              assertThat(q.viewer().value()).isEqualTo(caller);
              assertThat(q.text()).isEqualTo("java");
              assertThat(q.onlyOpen()).isFalse();
              assertThat(q.page()).isZero();
              assertThat(q.size()).isEqualTo(20);
            });
    assertThat(response.totalElements()).isEqualTo(7);
    assertThat(response.semantic()).isTrue();
    assertThat(response.content()).isEmpty();
  }

  @Test
  void whatWasAskedIsPassedOn() {
    controller.search(
        principal, new JobSearchController.Params(null, null, "GT", null, null, null, true, 2, 5));

    assertThat(asked.get(0).country()).isEqualTo("GT");
    assertThat(asked.get(0).onlyOpen()).isTrue();
    assertThat(asked.get(0).page()).isEqualTo(2);
    assertThat(asked.get(0).size()).isEqualTo(5);
  }
}
