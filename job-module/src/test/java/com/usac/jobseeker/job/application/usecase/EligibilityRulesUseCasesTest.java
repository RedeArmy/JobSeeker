package com.usac.jobseeker.job.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.InvalidStateException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.StaleStateException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.support.EligibilityRulesView;
import com.usac.jobseeker.job.application.support.JobPostingView;
import com.usac.jobseeker.job.application.usecase.geteligibilityrules.GetEligibilityRulesQuery;
import com.usac.jobseeker.job.application.usecase.geteligibilityrules.GetEligibilityRulesService;
import com.usac.jobseeker.job.application.usecase.getjobposting.GetJobPostingQuery;
import com.usac.jobseeker.job.application.usecase.getjobposting.GetJobPostingService;
import com.usac.jobseeker.job.application.usecase.listjobpostings.ListJobPostingsQuery;
import com.usac.jobseeker.job.application.usecase.listjobpostings.ListJobPostingsService;
import com.usac.jobseeker.job.application.usecase.manageeligibilityrules.ManageEligibilityRulesCommand;
import com.usac.jobseeker.job.application.usecase.manageeligibilityrules.ManageEligibilityRulesService;
import com.usac.jobseeker.job.application.usecase.validatejobeligibility.JobEligibilityResult;
import com.usac.jobseeker.job.application.usecase.validatejobeligibility.ValidateJobEligibilityQuery;
import com.usac.jobseeker.job.application.usecase.validatejobeligibility.ValidateJobEligibilityService;
import com.usac.jobseeker.job.domain.model.CandidateFacts;
import com.usac.jobseeker.job.domain.model.EligibilityCases;
import com.usac.jobseeker.job.domain.model.EligibilityRule;
import com.usac.jobseeker.job.domain.model.EligibilityRuleDraft;
import com.usac.jobseeker.job.domain.model.EligibilityRuleType;
import com.usac.jobseeker.job.domain.model.JobPosting;
import com.usac.jobseeker.job.domain.model.JobStatus;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Gestionar, leer y validar las reglas de elegibilidad (BR-ELIG-01 a 08, TDD de job §4.2). */
class EligibilityRulesUseCasesTest {

  private final JobFixture f = new JobFixture();
  private final List<String> lookups = new ArrayList<>();
  private final ManageEligibilityRulesService manage =
      new ManageEligibilityRulesService(f.store.eligibility, f.change, f.clock());
  private final GetEligibilityRulesService get =
      new GetEligibilityRulesService(
          f.store.eligibility, f.change, (u, o) -> f.metrics.add(u + ":" + o));
  private final ValidateJobEligibilityService validate =
      new ValidateJobEligibilityService(
          f.store.eligibility,
          account -> {
            lookups.add(account.value().toString());
            return f.store.eligibility.of(account);
          },
          f.store.eligibility,
          (u, o) -> f.metrics.add(u + ":" + o));
  private final AccountId candidate = new AccountId(UUID.randomUUID());

  private static final EligibilityRule RELOCATION = EligibilityCases.rules().get(8);

  private EligibilityRulesView replace(JobPostingView view, EligibilityRule... rules) {
    List<EligibilityRuleDraft> drafts = new ArrayList<>();
    for (EligibilityRule rule : rules) {
      drafts.add(EligibilityCases.draftOf(rule));
    }
    return manage.execute(
        new ManageEligibilityRulesCommand(
            f.owner, view.posting().id(), view.posting().version(), drafts));
  }

  private JobEligibilityResult verdict(JobPosting posting) {
    return validate.execute(new ValidateJobEligibilityQuery(candidate, posting.id().value()));
  }

  @Test
  void theOwnerReplacesTheRulesAdvancingTheVersionWithoutAnEvent() {
    JobPostingView published = JobStates.published(f);
    int eventsBefore = f.events.size();

    EligibilityRulesView saved = replace(published, RELOCATION);

    assertThat(saved.rules()).containsExactly(RELOCATION);
    assertThat(saved.posting().version()).isEqualTo(published.posting().version() + 1);
    // BR-ELIG-06: las reglas no tocan el score, así que `matching` no recibe nada.
    assertThat(f.events).hasSize(eventsBefore);
    assertThat(get.execute(new GetEligibilityRulesQuery(f.owner, published.posting().id())).rules())
        .containsExactly(RELOCATION);
  }

  @Test
  void sendingTheSameSetChangesNothing() {
    EligibilityRulesView first = replace(f.draft(), RELOCATION);
    EligibilityRulesView again =
        manage.execute(
            new ManageEligibilityRulesCommand(
                f.owner,
                first.posting().id(),
                first.posting().version(),
                List.of(EligibilityCases.draftOf(RELOCATION))));

    assertThat(again.posting().version()).isEqualTo(first.posting().version());
    assertThat(f.metrics).contains("manage_eligibility_rules:unchanged");
  }

  @Test
  void anotherRecruitersPostingDoesNotExistAndANonRecruiterIsForbidden() {
    JobPostingView draft = f.draft();
    ManageEligibilityRulesCommand byStranger =
        new ManageEligibilityRulesCommand(
            f.stranger, draft.posting().id(), draft.posting().version(), List.of());

    assertThatThrownBy(() -> manage.execute(byStranger)).isInstanceOf(NotFoundException.class);
    assertThatThrownBy(
            () -> get.execute(new GetEligibilityRulesQuery(f.stranger, draft.posting().id())))
        .isInstanceOf(NotFoundException.class);
    assertThatThrownBy(
            () ->
                manage.execute(
                    new ManageEligibilityRulesCommand(
                        candidate, draft.posting().id(), draft.posting().version(), List.of())))
        .isInstanceOf(ForbiddenCapabilityException.class);
  }

  @Test
  void aStaleVersionAnArchivedPostingAndAnInvalidRuleAreRejected() {
    JobPostingView draft = f.draft();
    JobPostingView archived = JobStates.archived(f);

    assertThatThrownBy(
            () ->
                manage.execute(
                    new ManageEligibilityRulesCommand(
                        f.owner, draft.posting().id(), draft.posting().version() + 1, List.of())))
        .isInstanceOf(StaleStateException.class);
    assertThatThrownBy(() -> replace(archived, RELOCATION))
        .isInstanceOf(InvalidStateException.class);
    assertThatThrownBy(
            () ->
                manage.execute(
                    new ManageEligibilityRulesCommand(
                        f.owner,
                        draft.posting().id(),
                        draft.posting().version(),
                        List.of(
                            new EligibilityRuleDraft(
                                EligibilityRuleType.MODALITY,
                                null,
                                null,
                                null,
                                null,
                                null,
                                null,
                                null,
                                null,
                                null,
                                null,
                                null,
                                null,
                                null)))))
        .isInstanceOf(ValidationFailedException.class);
  }

  @Test
  void withoutActiveRulesTheProfileIsNotEvenRead() {
    JobPostingView published = JobStates.published(f);

    assertThat(verdict(published.posting()).eligible()).isTrue();
    assertThat(lookups).isEmpty();
  }

  @Test
  void aMissingDatumBlocksAndSaysWhichRuleAndWhy() {
    JobPostingView published = JobStates.published(f);
    replace(published, RELOCATION);

    JobEligibilityResult verdict = verdict(published.posting());

    assertThat(verdict.unmet())
        .containsExactly(
            new JobEligibilityResult.Unmet(0, "RELOCATION_WILLINGNESS", "MISSING_DATA", true));
    assertThat(f.metrics).contains("validate_job_eligibility:not_eligible");
  }

  @Test
  void anInvitationMakesTheCandidateEligibleWithoutReadingTheProfile() {
    JobPostingView published = JobStates.published(f);
    replace(published, RELOCATION);
    f.store.eligibility.invite(published.posting().id(), candidate);

    JobEligibilityResult verdict = verdict(published.posting());

    assertThat(verdict.eligible()).isTrue();
    assertThat(verdict.invited()).isTrue();
    assertThat(lookups).isEmpty();
  }

  // BR-ELIG-04 y BR-VIS-07: la vacante que una regla le oculta no está en su listado ni existe.
  @Test
  void aHiddenPostingIsLeftOutOfTheListingAndItsDetailIsNotFound() {
    f.capabilities.candidates.add(candidate);
    JobPostingView hidden = JobStates.published(f);
    JobPostingView open = JobStates.published(f);
    replace(hidden, RELOCATION);
    ListJobPostingsService list =
        new ListJobPostingsService(
            f.store, f.capabilities, (u, o) -> {}, f.successions, f.store.eligibility);
    GetJobPostingService detail =
        new GetJobPostingService(
            f.store, f.store, f.capabilities, (u, o) -> {}, f.access, validate);

    assertThat(
            list.execute(
                    new ListJobPostingsQuery(candidate, ListJobPostingsQuery.Scope.OPEN, 0, 20))
                .content())
        .extracting(JobPosting::id)
        .containsExactly(open.posting().id());
    assertThatThrownBy(
            () -> detail.execute(new GetJobPostingQuery(candidate, hidden.posting().id())))
        .isInstanceOf(NotFoundException.class);

    f.store.eligibility.facts.put(candidate, EligibilityCases.fits());
    assertThat(
            detail
                .execute(new GetJobPostingQuery(candidate, hidden.posting().id()))
                .posting()
                .status())
        .isEqualTo(JobStatus.PUBLISHED);
    assertThat(f.store.eligibility.of(new AccountId(UUID.randomUUID())))
        .isEqualTo(CandidateFacts.NONE);
  }
}
