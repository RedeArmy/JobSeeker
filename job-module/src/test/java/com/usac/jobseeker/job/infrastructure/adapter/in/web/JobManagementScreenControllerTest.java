package com.usac.jobseeker.job.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.PublishingDeniedException;
import com.usac.jobseeker.common.domain.error.StaleStateException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.support.ApplicationQuestionsView;
import com.usac.jobseeker.job.application.support.EligibilityRulesView;
import com.usac.jobseeker.job.application.support.JobPostingView;
import com.usac.jobseeker.job.application.usecase.createjobposting.CreateJobPostingCommand;
import com.usac.jobseeker.job.application.usecase.listjobinvitations.JobInvitation;
import com.usac.jobseeker.job.application.usecase.listsavedquestions.SavedQuestionsView;
import com.usac.jobseeker.job.application.usecase.manageeligibilityrules.ManageEligibilityRulesCommand;
import com.usac.jobseeker.job.application.usecase.managejobrequirements.ManageJobRequirementsCommand;
import com.usac.jobseeker.job.application.usecase.revokeinvitation.RevokeInvitationCommand;
import com.usac.jobseeker.job.application.usecase.transitionjobposting.TransitionJobPostingCommand;
import com.usac.jobseeker.job.domain.model.EligibilityCases;
import com.usac.jobseeker.job.domain.model.EligibilityRule;
import com.usac.jobseeker.job.domain.model.EligibilityRuleType;
import com.usac.jobseeker.job.domain.model.Initiator;
import com.usac.jobseeker.job.domain.model.JobDetails;
import com.usac.jobseeker.job.domain.model.JobPosting;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import com.usac.jobseeker.job.domain.model.JobRequirement;
import com.usac.jobseeker.job.domain.model.JobStatus;
import com.usac.jobseeker.job.domain.model.RequirementType;
import com.usac.jobseeker.job.domain.model.WorkModality;
import java.security.Principal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.ui.ExtendedModelMap;

/** La gestión en la web solo traduce: arma comandos con la sesión y la versión que se veía. */
class JobManagementScreenControllerTest {

  private static final Instant NOW = Instant.parse("2026-11-30T10:00:00Z");

  private final UUID caller = UUID.randomUUID();
  private final Principal principal = caller::toString;
  private final String id = UUID.randomUUID().toString();
  private final List<CreateJobPostingCommand> created = new ArrayList<>();
  private final List<ManageJobRequirementsCommand> replaced = new ArrayList<>();
  private final List<TransitionJobPostingCommand> moved = new ArrayList<>();
  private boolean owned = true;
  private final List<ManageEligibilityRulesCommand> ruleChanges = new ArrayList<>();
  private final List<RevokeInvitationCommand> revoked = new ArrayList<>();
  private final UUID invitedProfile = UUID.randomUUID();
  private final List<JobInvitation> invitations = List.of(new JobInvitation(invitedProfile, NOW));
  private List<EligibilityRule> rules = List.of(EligibilityCases.rules().get(0));
  private JobStatus status = JobStatus.DRAFT;

  private static final JobRequirement JAVA =
      new JobRequirement(RequirementType.SKILL, true, "Java", 3, null, null, null, null);

  private JobPosting posting() {
    JobPosting draft =
        JobPosting.create(
            new JobPostingId(UUID.fromString(id)),
            new AccountId(caller),
            JobDetails.of("Backend", "Java", WorkModality.REMOTE, "GT", null, null, null, null),
            NOW);
    return status == JobStatus.DRAFT
        ? draft
        : draft.transition(JobStatus.PUBLISHED, Initiator.OWNER, true, NOW);
  }

  private JobPostingView view() {
    return new JobPostingView(posting(), List.of(JAVA), owned);
  }

  private final JobManagementScreenController controller =
      new JobManagementScreenController(
          command -> {
            created.add(command);
            return view();
          },
          command -> view(),
          command -> {
            replaced.add(command);
            return view();
          },
          command -> {
            moved.add(command);
            return view();
          },
          command -> view(),
          command -> view(),
          query -> new EligibilityRulesView(posting(), rules),
          command -> {
            ruleChanges.add(command);
            return new EligibilityRulesView(posting(), rules);
          },
          revoked::add,
          new ManagePage(
              query -> view(),
              query -> new EligibilityRulesView(posting(), rules),
              query -> invitations,
              query -> new ApplicationQuestionsView(posting(), List.of(), true),
              recruiter -> List.of(),
              recruiter -> new SavedQuestionsView(List.of(), false, true, false)));

  private static JobManagementScreenController.DetailsForm details(String description) {
    return new JobManagementScreenController.DetailsForm(
        "Backend", description, null, null, null, null, null, null, 1L);
  }

  private static JobManagementScreenController.RequirementForm years(long version) {
    return new JobManagementScreenController.RequirementForm(
        RequirementType.EXPERIENCE_YEARS, null, null, null, null, 2, null, null, version);
  }

  @Test
  void creatingGoesToTheManagementOfTheNewDraftWithTheLineBreaksOfTheApi() {
    var response = controller.createPosting(principal, details("a\r\nb"));

    assertThat(response.getHeaders().getFirst("HX-Redirect"))
        .isEqualTo("/app/jobs/" + id + "/manage");
    assertThat(created)
        .singleElement()
        .satisfies(
            c -> {
              assertThat(c.owner().value()).isEqualTo(caller);
              assertThat(c.details().description()).isEqualTo("a\nb");
            });
  }

  @Test
  void aRequirementIsAddedOrRemovedOverTheStoredListWithTheVersionThatWasSeen() {
    var model = new ExtendedModelMap();

    assertThat(controller.addRequirement(principal, id, years(1), model))
        .isEqualTo("job/manage :: content");
    controller.removeRequirement(principal, id, 0, 1L, new ExtendedModelMap());

    assertThat(replaced).hasSize(2);
    assertThat(replaced.get(0).requirements())
        .extracting(r -> r.type())
        .containsExactly(RequirementType.SKILL, RequirementType.EXPERIENCE_YEARS);
    assertThat(replaced.get(1).requirements()).isEmpty();
    assertThat(model).containsEntry("notice", "Requisitos actualizados.");
  }

  private static JobManagementScreenController.RuleForm modality(long version) {
    return new JobManagementScreenController.RuleForm(
        EligibilityRuleType.MODALITY,
        true,
        null,
        null,
        null,
        null,
        List.of(WorkModality.REMOTE),
        null,
        null,
        null,
        null,
        null,
        null,
        version);
  }

  @Test
  void aRuleIsAddedToggledOrRemovedOverTheStoredListWithTheVersionThatWasSeen() {
    var model = new ExtendedModelMap();

    assertThat(controller.addRule(principal, id, modality(1), model))
        .isEqualTo("job/manage :: content");
    controller.toggleRule(principal, id, 0, false, 1L, new ExtendedModelMap());
    controller.removeRule(principal, id, 0, 1L, new ExtendedModelMap());

    assertThat(ruleChanges).hasSize(3);
    assertThat(ruleChanges.get(0).rules())
        .extracting(r -> r.type())
        .containsExactly(EligibilityRuleType.COUNTRY_OF_RESIDENCE, EligibilityRuleType.MODALITY);
    assertThat(ruleChanges.get(0).rules().get(1).hideIfNotEligible()).isTrue();
    assertThat(ruleChanges.get(1).rules().get(0).active()).isFalse();
    assertThat(ruleChanges.get(2).rules()).isEmpty();
    assertThat(ruleChanges).allSatisfy(c -> assertThat(c.expectedVersion()).isEqualTo(1L));
    assertThat(model).containsEntry("notice", "Reglas de elegibilidad actualizadas.");
    assertThat(model.get("rules"))
        .asInstanceOf(org.assertj.core.api.InstanceOfAssertFactories.LIST)
        .singleElement()
        .isEqualTo(new JobManagementScreenController.RuleLine("Residir en GT, SV", true, true));
  }

  @Test
  void theCountriesOfARuleAreReadFromACommaSeparatedListInUpperCase() {
    var form =
        new JobManagementScreenController.RuleForm(
            EligibilityRuleType.COUNTRY_OF_RESIDENCE,
            null,
            " gt, sv ,",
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
            1L);

    assertThat(form.draft().countries()).containsExactly("GT", "SV");
    assertThat(form.draft().active()).isTrue();
  }

  @Test
  void anInvitationIsListedByItsOpaqueProfileAndRevokedFromTheScreen() {
    var model = new ExtendedModelMap();

    assertThat(controller.revokeInvitation(principal, id, invitedProfile.toString(), model))
        .isEqualTo("job/manage :: content");

    assertThat(revoked)
        .singleElement()
        .satisfies(
            r -> {
              assertThat(r.owner().value()).isEqualTo(caller);
              assertThat(r.candidateProfileId()).isEqualTo(invitedProfile);
            });
    assertThat(model).containsEntry("notice", "Invitación revocada.");
    assertThat(model.get("invitations"))
        .asInstanceOf(org.assertj.core.api.InstanceOfAssertFactories.LIST)
        .singleElement()
        .extracting("profileId")
        .isEqualTo(invitedProfile);
  }

  @Test
  void anOldVersionOrAMissingRulePositionIsRejectedWithoutTouchingTheRules() {
    var model = new ExtendedModelMap();
    var outdated = modality(9);

    assertThatThrownBy(() -> controller.addRule(principal, id, outdated, model))
        .isInstanceOf(StaleStateException.class);
    assertThatThrownBy(() -> controller.removeRule(principal, id, 3, 1L, model))
        .isInstanceOf(StaleStateException.class);
    assertThat(ruleChanges).isEmpty();
  }

  @Test
  void anOldVersionOrAMissingPositionIsRejectedWithoutTouchingTheList() {
    var model = new ExtendedModelMap();
    var outdated = years(9);

    assertThatThrownBy(() -> controller.addRequirement(principal, id, outdated, model))
        .isInstanceOf(StaleStateException.class);
    assertThatThrownBy(() -> controller.removeRequirement(principal, id, 5, 1L, model))
        .isInstanceOf(StaleStateException.class);
    assertThat(replaced).isEmpty();
  }

  @Test
  void whoDoesNotManageThePostingDoesNotSeeTheScreen() {
    owned = false;
    var model = new ExtendedModelMap();

    assertThatThrownBy(() -> controller.manage(principal, id, model))
        .isInstanceOf(NotFoundException.class);
    assertThatThrownBy(() -> controller.manage(principal, "x", model))
        .isInstanceOf(NotFoundException.class);
  }

  @Test
  void theButtonsComeFromTheStateMachine() {
    var model = new ExtendedModelMap();
    controller.manage(principal, id, model);
    var draft = (JobManagementScreenController.Managed) model.get("job");
    assertThat(draft.canPublish()).isTrue();
    assertThat(draft.canDelete()).isTrue();
    assertThat(draft.canClose()).isFalse();
    assertThat(draft.published()).isFalse();

    status = JobStatus.PUBLISHED;
    controller.manage(principal, id, model);
    var open = (JobManagementScreenController.Managed) model.get("job");
    assertThat(open.canClose()).isTrue();
    assertThat(open.canPublish()).isFalse();
    assertThat(open.canReopen()).isFalse();
    assertThat(open.canDelete()).isFalse();
  }

  @Test
  void deletingReturnsToMyPostings() {
    var response = controller.delete(principal, id, 1L);

    assertThat(response.getHeaders().getFirst("HX-Redirect")).isEqualTo("/app/jobs/mine");
    assertThat(moved)
        .singleElement()
        .satisfies(c -> assertThat(c.to()).isEqualTo(JobStatus.DELETED));
  }

  @Test
  void everyRejectionSaysWhatToFix() {
    var model = new ExtendedModelMap();
    assertThat(
            controller.invalid(
                new com.usac.jobseeker.common.domain.error.ValidationFailedException(
                    List.of(
                        new FieldViolation("title", "REQUIRED"),
                        new FieldViolation("requirements", "REQUIRED_TO_PUBLISH"),
                        new FieldViolation("requirements[1]", "DUPLICATE"),
                        new FieldViolation("requirements[0].minYears", "OUT_OF_RANGE"),
                        new FieldViolation("otro", "RARO"))),
                model))
        .isEqualTo("job/manage :: errors");
    assertThat((List<?>) model.get("errors"))
        .asInstanceOf(org.assertj.core.api.InstanceOfAssertFactories.list(String.class))
        .containsExactly(
            "El título es obligatorio.",
            "Una vacante publicada necesita al menos una habilidad o un nivel de formación.",
            "Ese requisito ya está en la lista.",
            "El requisito está fuera del rango permitido.",
            "El dato no es válido.");
    for (var reason : PublishingDeniedException.Reason.values()) {
      controller.publishingDenied(new PublishingDeniedException(reason), model);
      assertThat(model.get("errors").toString()).contains("publica");
    }
    assertThat(controller.unreadable(model)).isEqualTo("job/manage :: errors");
    assertThat(controller.notAllowedNow(model)).isEqualTo("job/manage :: errors");
    assertThat(controller.stale(model)).isEqualTo("job/manage :: errors");
    assertThat(controller.notFound()).isEqualTo("job/not-found");
    assertThat(controller.forbidden()).isEqualTo("job/forbidden");
  }
}
