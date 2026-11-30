package com.usac.jobseeker.job.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.job.application.support.JobPostingView;
import com.usac.jobseeker.job.application.support.SuccessionPort;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * BR-JOB-26: los procesos de una empresa son de la empresa. Quien la deja ya no los gestiona; las
 * vacantes personales siguen siendo suyas, y si vuelve a la empresa las recupera.
 */
class PostingAccessTest {

  private final JobFixture f = new JobFixture();
  private final UUID company = UUID.randomUUID();

  private void memberOf(UUID companyId) {
    f.successions.plans.put(
        f.owner, new SuccessionPort.Plan(Optional.ofNullable(companyId), Optional.empty()));
  }

  @Test
  void leavingTheCompanyTakesAwayItsPostingsButNotThePersonalOnes() {
    JobPostingView personal = JobStates.published(f);
    JobPostingView ofCompany = JobStates.published(f);
    f.successions.companiesByPosting.put(ofCompany.posting().id(), company);
    memberOf(company);
    assertThat(f.access.manages(f.owner, ofCompany.posting())).isTrue();

    memberOf(null);

    assertThat(f.access.manages(f.owner, ofCompany.posting())).isFalse();
    assertThat(f.access.manages(f.owner, personal.posting())).isTrue();
    var id = ofCompany.posting().id();
    assertThatThrownBy(() -> f.change.requireOwned("x", f.owner, id))
        .isInstanceOf(NotFoundException.class);

    // En otra empresa tampoco: las nuevas serán de esa, pero esta no le pertenece.
    memberOf(UUID.randomUUID());
    assertThat(f.access.manages(f.owner, ofCompany.posting())).isFalse();
    memberOf(company);
    assertThat(f.access.manages(f.owner, ofCompany.posting())).isTrue();
    assertThat(f.access.manages(f.stranger, ofCompany.posting())).isFalse();
  }
}
