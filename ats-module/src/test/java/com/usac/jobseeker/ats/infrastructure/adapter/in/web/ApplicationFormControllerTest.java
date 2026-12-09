package com.usac.jobseeker.ats.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.job.application.usecase.prefillapplicationform.ApplicationForm;
import com.usac.jobseeker.job.application.usecase.prefillapplicationform.PrefillApplicationFormQuery;
import java.security.Principal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** La API del formulario solo traduce: la identidad sale del token y el resto es de `job`. */
class ApplicationFormControllerTest {

  private final UUID caller = UUID.randomUUID();
  private final Principal principal = caller::toString;
  private final List<PrefillApplicationFormQuery> asked = new ArrayList<>();

  private final ApplicationFormController controller =
      new ApplicationFormController(
          query -> {
            asked.add(query);
            return new ApplicationForm("huella", List.of());
          });

  @Test
  void itAsksForTheCallersFormOfTheJob() {
    UUID job = UUID.randomUUID();

    var form = controller.applicationForm(principal, job.toString());

    assertThat(form.fingerprint()).isEqualTo("huella");
    assertThat(asked)
        .singleElement()
        .satisfies(
            q -> {
              assertThat(q.jobPostingId()).isEqualTo(job);
              assertThat(q.candidate().value()).isEqualTo(caller);
            });
  }

  @Test
  void aJobThatIsNotAnIdDoesNotExist() {
    assertThatThrownBy(() -> controller.applicationForm(principal, "x"))
        .isInstanceOf(NotFoundException.class);
    assertThat(asked).isEmpty();
  }
}
