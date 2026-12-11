package com.usac.jobseeker.ats.application.usecase.managesubstages;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.ats.application.support.ActorCapabilityPort;
import com.usac.jobseeker.ats.application.support.InMemoryApplications;
import com.usac.jobseeker.ats.application.support.InMemorySubstages;
import com.usac.jobseeker.ats.application.usecase.listsubstages.ListSubstagesQuery;
import com.usac.jobseeker.ats.application.usecase.listsubstages.ListSubstagesService;
import com.usac.jobseeker.ats.domain.model.PipelineStage;
import com.usac.jobseeker.ats.domain.model.PipelineSubstage;
import com.usac.jobseeker.common.domain.error.AlreadyExistsException;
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

/** REQ-R-01 y BR-TRACK-03: estados internos del reclutador dentro de las columnas fijas. */
class ManageSubstagesServiceTest {

  private final AccountId recruiter = new AccountId(UUID.randomUUID());
  private final UUID job = UUID.randomUUID();
  private final InMemorySubstages store = new InMemorySubstages();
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

  private final ManageSubstagesService service =
      new ManageSubstagesService(
          capabilities,
          (owner, jobId) ->
              owner.equals(recruiter) && jobId.equals(job)
                  ? Optional.of("PUBLISHED")
                  : Optional.empty(),
          store,
          (u, o) -> metrics.add(o),
          UUID::randomUUID,
          Clock.fixed(Instant.parse("2026-12-10T10:00:00Z"), ZoneOffset.UTC));

  private List<PipelineSubstage> add(PipelineStage stage, String name) {
    return service.execute(new ManageSubstagesCommand.Add(recruiter, job, stage, name));
  }

  @Test
  void addingKeepsTheNameCleanAndAppendsAtTheEndOfItsColumn() {
    add(PipelineStage.OFFER, "  Pendiente de aprobar sueldo ");
    List<PipelineSubstage> all = add(PipelineStage.OFFER, "Oferta enviada");

    assertThat(all)
        .extracting(PipelineSubstage::name)
        .containsExactly("Pendiente de aprobar sueldo", "Oferta enviada");
    assertThat(all).extracting(PipelineSubstage::position).containsExactly(0, 1);
    assertThat(metrics).containsExactly("add", "add");
  }

  @Test
  void theSameNameInTheSameColumnIsRejectedWhateverTheCaseButAnotherColumnMayRepeatIt() {
    add(PipelineStage.REVIEW, "Prueba técnica");

    assertThatThrownBy(() -> add(PipelineStage.REVIEW, "PRUEBA TÉCNICA".replace("É", "é")))
        .isInstanceOf(AlreadyExistsException.class);
    assertThat(add(PipelineStage.INTERVIEW, "Prueba técnica")).hasSize(2);
  }

  @Test
  void aBlankOrTooLongOrControlNameIsRejectedWithItsField() {
    for (String bad : new String[] {null, "   ", "x".repeat(61), "a\nb"}) {
      assertThatThrownBy(() -> add(PipelineStage.NEW, bad))
          .isInstanceOf(ValidationFailedException.class);
    }
    assertThat(store.rows).isEmpty();
  }

  @Test
  void aColumnAcceptsEightAndAJobTwentyFour() {
    for (int i = 0; i < PipelineSubstage.MAX_PER_STAGE; i++) {
      add(PipelineStage.NEW, "n" + i);
    }
    assertThatThrownBy(() -> add(PipelineStage.NEW, "uno más"))
        .isInstanceOf(ValidationFailedException.class);
    for (int i = 0; i < 8; i++) {
      add(PipelineStage.REVIEW, "r" + i);
      add(PipelineStage.INTERVIEW, "i" + i);
    }
    assertThatThrownBy(() -> add(PipelineStage.OFFER, "el 25"))
        .isInstanceOf(ValidationFailedException.class);
    assertThat(metrics).contains("limit");
  }

  @Test
  void renamingChecksTheNewNameAgainstTheOthersOfTheColumn() {
    add(PipelineStage.REVIEW, "A");
    List<PipelineSubstage> two = add(PipelineStage.REVIEW, "B");
    UUID b = two.get(1).id();

    assertThat(service.execute(new ManageSubstagesCommand.Rename(recruiter, job, b, " Revisión ")))
        .extracting(PipelineSubstage::name)
        .containsExactlyInAnyOrder("A", "Revisión");
    assertThatThrownBy(
            () -> service.execute(new ManageSubstagesCommand.Rename(recruiter, job, b, "a")))
        .isInstanceOf(AlreadyExistsException.class);
  }

  @Test
  void reorderingNeedsEveryStateOfTheColumnExactlyOnce() {
    add(PipelineStage.OFFER, "De otra columna");
    add(PipelineStage.REVIEW, "A");
    add(PipelineStage.REVIEW, "B");
    List<PipelineSubstage> review =
        add(PipelineStage.REVIEW, "C").stream()
            .filter(s -> s.stage() == PipelineStage.REVIEW)
            .toList();
    UUID a = review.get(0).id();
    UUID b = review.get(1).id();
    UUID c = review.get(2).id();

    List<PipelineSubstage> ordered =
        service.execute(
            new ManageSubstagesCommand.Reorder(
                recruiter, job, PipelineStage.REVIEW, List.of(c, a, b)));

    assertThat(ordered)
        .filteredOn(s -> s.stage() == PipelineStage.REVIEW)
        .extracting(PipelineSubstage::name)
        .containsExactly("C", "A", "B");
    assertThat(ordered).extracting(PipelineSubstage::name).contains("De otra columna");
    for (List<UUID> wrong :
        List.of(List.of(a, b), List.of(a, b, c, c), List.of(a, b, UUID.randomUUID()))) {
      assertThatThrownBy(
              () ->
                  service.execute(
                      new ManageSubstagesCommand.Reorder(
                          recruiter, job, PipelineStage.REVIEW, wrong)))
          .isInstanceOf(ValidationFailedException.class);
    }
  }

  @Test
  void aMissingOrderIsTreatedAsEmptyAndRejectedUnlessTheColumnHasNoStates() {
    assertThat(
            service.execute(
                new ManageSubstagesCommand.Reorder(recruiter, job, PipelineStage.NEW, null)))
        .isEmpty();
    add(PipelineStage.NEW, "A");
    assertThatThrownBy(
            () ->
                service.execute(
                    new ManageSubstagesCommand.Reorder(recruiter, job, PipelineStage.NEW, null)))
        .isInstanceOf(ValidationFailedException.class);
  }

  @Test
  void removingLeavesItsApplicationsWithoutALabel() {
    UUID id = add(PipelineStage.OFFER, "Pendiente").get(0).id();
    UUID application = UUID.randomUUID();
    store.assign(application, id, Instant.EPOCH);

    assertThat(service.execute(new ManageSubstagesCommand.Remove(recruiter, job, id))).isEmpty();

    assertThat(store.substageOf(application)).isEmpty();
  }

  @Test
  void aSubstageOfAnotherJobDoesNotExistForTheCaller() {
    UUID foreign = store.put(UUID.randomUUID(), PipelineStage.NEW, "Ajeno").id();

    assertThatThrownBy(
            () -> service.execute(new ManageSubstagesCommand.Remove(recruiter, job, foreign)))
        .isInstanceOf(NotFoundException.class);
    assertThatThrownBy(
            () -> service.execute(new ManageSubstagesCommand.Rename(recruiter, job, foreign, "x")))
        .isInstanceOf(NotFoundException.class);
  }

  @Test
  void aStrangersJobDoesNotExistAndANonRecruiterIsForbidden() {
    var stranger = new AccountId(UUID.randomUUID());

    assertThatThrownBy(
            () ->
                service.execute(
                    new ManageSubstagesCommand.Add(stranger, job, PipelineStage.NEW, "x")))
        .isInstanceOf(NotFoundException.class);
    isRecruiter = false;
    assertThatThrownBy(() -> add(PipelineStage.NEW, "x"))
        .isInstanceOf(ForbiddenCapabilityException.class);
    assertThat(metrics).contains("not_found", "forbidden");
  }

  @Test
  void listingShowsTheStatesAndTheLabelOfEachApplicationAndHidesForeignJobs() {
    var applications = new InMemoryApplications();
    var list =
        new ListSubstagesService(
            capabilities,
            (owner, jobId) ->
                owner.equals(recruiter) && jobId.equals(job)
                    ? Optional.of("PUBLISHED")
                    : Optional.empty(),
            store,
            applications);
    UUID id = add(PipelineStage.INTERVIEW, "Técnica").get(0).id();
    var applied =
        applications.put(
            com.usac.jobseeker.ats.domain.model.Application.submit(
                new com.usac.jobseeker.ats.domain.model.ApplicationId(UUID.randomUUID()),
                UUID.randomUUID(),
                new AccountId(UUID.randomUUID()),
                job,
                UUID.randomUUID(),
                UUID.randomUUID(),
                Instant.EPOCH));
    store.assign(applied.id().value(), id, Instant.EPOCH);

    var board = list.execute(new ListSubstagesQuery(recruiter, job));
    assertThat(board.substages()).extracting(PipelineSubstage::id).containsExactly(id);
    assertThat(board.assignments()).containsEntry(applied.id().value(), id);
    assertThatThrownBy(() -> list.execute(new ListSubstagesQuery(recruiter, UUID.randomUUID())))
        .isInstanceOf(NotFoundException.class);
    isRecruiter = false;
    assertThatThrownBy(() -> list.execute(new ListSubstagesQuery(recruiter, job)))
        .isInstanceOf(ForbiddenCapabilityException.class);
  }
}
