package com.usac.jobseeker.ats.application.usecase.managestagemessages;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.ats.application.support.ActorCapabilityPort;
import com.usac.jobseeker.ats.application.support.InMemoryApplications;
import com.usac.jobseeker.ats.application.support.InMemoryStageMessages;
import com.usac.jobseeker.ats.application.usecase.getstagemessage.GetStageMessageQuery;
import com.usac.jobseeker.ats.application.usecase.getstagemessage.GetStageMessageService;
import com.usac.jobseeker.ats.application.usecase.liststagemessages.ListStageMessagesQuery;
import com.usac.jobseeker.ats.application.usecase.liststagemessages.ListStageMessagesService;
import com.usac.jobseeker.ats.domain.model.Application;
import com.usac.jobseeker.ats.domain.model.ApplicationId;
import com.usac.jobseeker.ats.domain.model.ChangeInitiator;
import com.usac.jobseeker.ats.domain.model.PipelineStage;
import com.usac.jobseeker.ats.domain.model.RejectionReason;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** REQ-R-06: un mensaje por columna que el candidato ve dentro de la aplicación. */
class StageMessagesServicesTest {

  private static final Instant NOW = Instant.parse("2026-12-10T10:00:00Z");

  private final AccountId recruiter = new AccountId(UUID.randomUUID());
  private final AccountId candidate = new AccountId(UUID.randomUUID());
  private final UUID job = UUID.randomUUID();
  private final InMemoryStageMessages store = new InMemoryStageMessages();
  private final InMemoryApplications applications = new InMemoryApplications();
  private final List<String> metrics = new ArrayList<>();
  private boolean isRecruiter = true;

  private final ActorCapabilityPort capabilities =
      new ActorCapabilityPort() {
        @Override
        public boolean isCandidate(AccountId accountId) {
          return false;
        }

        @Override
        public boolean isRecruiter(AccountId accountId) {
          return isRecruiter;
        }
      };

  private final com.usac.jobseeker.ats.application.support.OwnedJobPort jobs =
      (owner, jobId) ->
          owner.equals(recruiter) && jobId.equals(job)
              ? Optional.of("PUBLISHED")
              : Optional.empty();

  private final ManageStageMessagesService manage =
      new ManageStageMessagesService(
          capabilities, jobs, store, (u, o) -> metrics.add(o), Clock.fixed(NOW, ZoneOffset.UTC));
  private final ListStageMessagesService list =
      new ListStageMessagesService(capabilities, jobs, store);
  private final GetStageMessageService get = new GetStageMessageService(applications, store);

  private Application applied() {
    return applications.put(
        Application.submit(
            new ApplicationId(UUID.randomUUID()),
            UUID.randomUUID(),
            candidate,
            job,
            UUID.randomUUID(),
            UUID.randomUUID(),
            NOW));
  }

  @Test
  void settingKeepsThePlainTextCleanReplacesAndClearing() {
    manage.execute(
        new ManageStageMessagesCommand.Set(
            recruiter, job, PipelineStage.REVIEW, "  Te escribimos pronto \n gracias "));
    var replaced =
        manage.execute(
            new ManageStageMessagesCommand.Set(
                recruiter, job, PipelineStage.REVIEW, "Revisamos tu CV"));

    assertThat(replaced).containsEntry(PipelineStage.REVIEW, "Revisamos tu CV").hasSize(1);
    assertThat(list.execute(new ListStageMessagesQuery(recruiter, job))).hasSize(1);
    assertThat(
            manage.execute(
                new ManageStageMessagesCommand.Clear(recruiter, job, PipelineStage.REVIEW)))
        .isEmpty();
    assertThat(metrics).containsExactly("set", "set", "clear");
  }

  @Test
  void aBlankTooLongOrControlTextIsRejectedAndNothingIsStored() {
    for (String bad : new String[] {null, "  ", "x".repeat(501), "a\u0000b"}) {
      assertThatThrownBy(
              () ->
                  manage.execute(
                      new ManageStageMessagesCommand.Set(recruiter, job, PipelineStage.NEW, bad)))
          .isInstanceOf(ValidationFailedException.class);
    }
    assertThat(store.rows).isEmpty();
  }

  @Test
  void aStrangersJobDoesNotExistAndANonRecruiterIsForbidden() {
    var stranger = new AccountId(UUID.randomUUID());

    assertThatThrownBy(
            () ->
                manage.execute(
                    new ManageStageMessagesCommand.Set(stranger, job, PipelineStage.NEW, "x")))
        .isInstanceOf(NotFoundException.class);
    assertThatThrownBy(() -> list.execute(new ListStageMessagesQuery(stranger, job)))
        .isInstanceOf(NotFoundException.class);
    isRecruiter = false;
    assertThatThrownBy(
            () ->
                manage.execute(
                    new ManageStageMessagesCommand.Clear(recruiter, job, PipelineStage.NEW)))
        .isInstanceOf(ForbiddenCapabilityException.class);
    assertThatThrownBy(() -> list.execute(new ListStageMessagesQuery(recruiter, job)))
        .isInstanceOf(ForbiddenCapabilityException.class);
  }

  @Test
  void theCandidateSeesTheMessageOfTheColumnTheyAreInOnlyWhileTheApplicationIsActive() {
    Application a = applied();
    manage.execute(
        new ManageStageMessagesCommand.Set(
            recruiter, job, PipelineStage.NEW, "Recibimos tu postulación"));
    manage.execute(
        new ManageStageMessagesCommand.Set(
            recruiter, job, PipelineStage.INTERVIEW, "Prepárate para la técnica"));

    assertThat(get.execute(new GetStageMessageQuery(candidate, a.id().value())))
        .contains("Recibimos tu postulación");

    Application moved =
        applications.put(
            a.changeStage(
                PipelineStage.INTERVIEW, ChangeInitiator.RECRUITER, UUID.randomUUID(), NOW));
    assertThat(get.execute(new GetStageMessageQuery(candidate, moved.id().value())))
        .contains("Prepárate para la técnica");
    assertThat(get.execute(new GetStageMessageQuery(candidate, UUID.randomUUID()))).isEmpty();
    assertThat(
            get.execute(
                new GetStageMessageQuery(new AccountId(UUID.randomUUID()), moved.id().value())))
        .isEmpty();

    applications.put(
        moved.reject(RejectionReason.NOT_A_FIT, ChangeInitiator.RECRUITER, UUID.randomUUID(), NOW));
    assertThat(get.execute(new GetStageMessageQuery(candidate, moved.id().value()))).isEmpty();
  }

  @Test
  void aColumnWithoutMessageShowsNothing() {
    Application a = applied();

    assertThat(get.execute(new GetStageMessageQuery(candidate, a.id().value()))).isEmpty();
  }

  @Test
  void aMessageMayHaveLineBreaksAndTabs() {
    var stored =
        manage.execute(
            new ManageStageMessagesCommand.Set(recruiter, job, PipelineStage.NEW, "uno\r\n\tdos"));

    assertThat(stored).containsEntry(PipelineStage.NEW, "uno\r\n\tdos");
  }
}
