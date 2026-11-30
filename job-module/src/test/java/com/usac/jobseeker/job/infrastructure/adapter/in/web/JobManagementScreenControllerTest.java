package com.usac.jobseeker.job.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.PublishingDeniedException;
import com.usac.jobseeker.common.domain.error.StaleStateException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.support.JobPostingView;
import com.usac.jobseeker.job.application.usecase.createjobposting.CreateJobPostingCommand;
import com.usac.jobseeker.job.application.usecase.managejobrequirements.ManageJobRequirementsCommand;
import com.usac.jobseeker.job.application.usecase.transitionjobposting.TransitionJobPostingCommand;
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
          query -> view(),
          query -> null,
          command -> {
            replaced.add(command);
            return view();
          },
          command -> {
            moved.add(command);
            return view();
          },
          command -> view(),
          command -> view());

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

  @Test
  void anOldVersionOrAMissingPositionIsRejectedWithoutTouchingTheList() {
    assertThatThrownBy(
            () -> controller.addRequirement(principal, id, years(9), new ExtendedModelMap()))
        .isInstanceOf(StaleStateException.class);
    assertThatThrownBy(
            () -> controller.removeRequirement(principal, id, 5, 1L, new ExtendedModelMap()))
        .isInstanceOf(StaleStateException.class);
    assertThat(replaced).isEmpty();
  }

  @Test
  void whoDoesNotManageThePostingDoesNotSeeTheScreen() {
    owned = false;

    assertThatThrownBy(() -> controller.manage(principal, id, new ExtendedModelMap()))
        .isInstanceOf(NotFoundException.class);
    assertThatThrownBy(() -> controller.manage(principal, "x", new ExtendedModelMap()))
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
