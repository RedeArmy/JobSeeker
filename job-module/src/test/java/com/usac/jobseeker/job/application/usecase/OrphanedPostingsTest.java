package com.usac.jobseeker.job.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.application.audit.AuditEntry;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.support.JobPostingView;
import com.usac.jobseeker.job.application.support.OrphanedPostings;
import com.usac.jobseeker.job.application.support.SuccessionPort;
import com.usac.jobseeker.job.application.usecase.assignorphanedposting.AssignOrphanedPostingCommand;
import com.usac.jobseeker.job.application.usecase.assignorphanedposting.AssignOrphanedPostingService;
import com.usac.jobseeker.job.application.usecase.getrecontactscope.GetRecontactScopeService;
import com.usac.jobseeker.job.application.usecase.listorphanedpostings.ListOrphanedPostingsService;
import com.usac.jobseeker.job.application.usecase.listorphanedpostings.ListOrphanedPostingsUseCase;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * BR-JOB-27: un operador da gestor a las vacantes de empresa que se quedaron sin él, solo a un
 * miembro de esa empresa; y el alcance para volver a invitar (BR-VIS-09 y 10).
 */
class OrphanedPostingsTest {

  private final JobFixture f = new JobFixture();
  private final UUID company = UUID.randomUUID();
  private final AccountId operator = new AccountId(UUID.randomUUID());
  private final AccountId colleague = f.stranger;
  private final List<AuditEntry> audit = new ArrayList<>();
  private final OrphanedPostings orphans = new OrphanedPostings(f.successions, f.successions);
  private final AssignOrphanedPostingService assign =
      new AssignOrphanedPostingService(
          operator::equals,
          orphans,
          new AssignOrphanedPostingService.Effects(f.successions, f.successions, audit::add),
          (u, o) -> f.metrics.add(u + ":" + o),
          f.clock());

  private JobPostingView companyPosting() {
    JobPostingView posting = JobStates.published(f);
    f.successions.companiesByPosting.put(posting.posting().id(), company);
    return posting;
  }

  private void memberOf(UUID companyId) {
    f.successions.plans.put(
        f.owner, new SuccessionPort.Plan(Optional.ofNullable(companyId), Optional.empty()));
  }

  private List<ListOrphanedPostingsUseCase.Orphan> listed() {
    return new ListOrphanedPostingsService(operator::equals, orphans).execute(operator);
  }

  @Test
  void aCompanyPostingIsOrphanedWhenItsRecruiterLeftOrIsGoneNotWhileInGrace() {
    JobPostingView posting = companyPosting();
    memberOf(company);
    assertThat(listed()).isEmpty();
    memberOf(null);
    assertThat(listed())
        .singleElement()
        .satisfies(o -> assertThat(o.jobPostingId()).isEqualTo(posting.posting().id().value()));
    f.successions.standings.put(f.owner, SuccessionPort.Standing.PENDING_DELETION);
    assertThat(listed()).isEmpty();
    memberOf(company);
    f.successions.standings.put(f.owner, SuccessionPort.Standing.GONE);
    assertThat(listed()).hasSize(1);
  }

  @Test
  void theOperatorAssignsItOnlyToAColleagueOfThatCompanyAndItIsAudited() {
    JobPostingView posting = companyPosting();
    memberOf(null);
    var command =
        new AssignOrphanedPostingCommand(operator, posting.posting().id().value(), colleague);

    assertThatThrownBy(() -> assign.execute(command)).isInstanceOf(ValidationFailedException.class);
    f.successions.receivers.add(colleague);
    assign.execute(command);

    assertThat(f.store.postings.get(posting.posting().id()).recruiterAccountId())
        .isEqualTo(colleague);
    assertThat(f.successions.notices).contains("POSTINGS_RECEIVED");
    assertThat(audit)
        .singleElement()
        .satisfies(a -> assertThat(a.action()).isEqualTo("ORPHANED_POSTING_ASSIGNED"));
  }

  @Test
  void onlyAnOperatorAndOnlyAnOrphanedPosting() {
    JobPostingView posting = companyPosting();
    memberOf(company);
    var attended =
        new AssignOrphanedPostingCommand(operator, posting.posting().id().value(), colleague);
    var stranger =
        new AssignOrphanedPostingCommand(colleague, posting.posting().id().value(), colleague);
    var list = new ListOrphanedPostingsService(operator::equals, orphans);

    assertThatThrownBy(() -> assign.execute(attended)).isInstanceOf(NotFoundException.class);
    assertThatThrownBy(() -> assign.execute(stranger)).isInstanceOf(NotFoundException.class);
    assertThatThrownBy(() -> list.execute(colleague)).isInstanceOf(NotFoundException.class);
  }

  @Test
  void invitingIsOnlyToAPublishedPostingOfTheCurrentCompany() {
    var scope = new GetRecontactScopeService(f.store, f.successions, f.access, f.successions);
    JobPostingView ofCompany = companyPosting();
    JobPostingView personal = JobStates.published(f);
    UUID id = ofCompany.posting().id().value();
    memberOf(company);

    assertThat(scope.canInviteTo(f.owner, id)).isTrue();
    assertThat(scope.invitablePostings(f.owner)).extracting(p -> p.id()).containsExactly(id);
    assertThat(scope.canInviteTo(f.owner, personal.posting().id().value())).isFalse();
    assertThat(scope.canInviteTo(colleague, id)).isFalse();
    assertThat(scope.canInviteTo(f.owner, UUID.randomUUID())).isFalse();
    memberOf(null);
    assertThat(scope.canInviteTo(f.owner, id)).isFalse();
    f.successions.former.add(id);
    assertThat(scope.formerPostings(f.owner)).containsExactly(id);
  }

  // BR-VIS-12: a un sugerido se le contacta desde una vacante propia y abierta, con o sin empresa.
  @Test
  void contactingASuggestedCandidateNeedsAnOpenPostingItManagesButNoCompany() {
    var scope = new GetRecontactScopeService(f.store, f.successions, f.access, f.successions);
    JobPostingView personal = JobStates.published(f);
    UUID id = personal.posting().id().value();

    assertThat(scope.canContactFor(f.owner, id)).isTrue();
    assertThat(scope.canInviteTo(f.owner, id)).as("el recontacto sí exige empresa").isFalse();
    assertThat(scope.canContactFor(colleague, id)).isFalse();
    assertThat(scope.canContactFor(f.owner, UUID.randomUUID())).isFalse();
  }
}
