package com.usac.jobseeker.job.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.common.application.outbox.OutboxEvent;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.support.JobPostingView;
import com.usac.jobseeker.job.application.support.SuccessionPort;
import com.usac.jobseeker.job.application.usecase.reassignownerpostings.ReassignOwnerPostingsCommand;
import com.usac.jobseeker.job.application.usecase.reassignownerpostings.ReassignOwnerPostingsService;
import com.usac.jobseeker.job.application.usecase.reassignownerpostings.ReassignOwnerPostingsUseCase.Result;
import com.usac.jobseeker.job.domain.event.JobPostingEvents;
import com.usac.jobseeker.job.domain.model.JobStatus;
import com.usac.jobseeker.job.infrastructure.adapter.in.event.OwnerAccountEventsConsumer;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * BR-JOB-23 a 25: las vacantes de la empresa pasan al respaldo al pedir la eliminación y vuelven si
 * se cancela; sin respaldo, las publicadas se cierran.
 */
class ReassignOwnerPostingsTest {

  private final JobFixture f = new JobFixture();
  private final UUID company = UUID.randomUUID();
  private final AccountId backup = f.stranger;
  private final ReassignOwnerPostingsService reassign =
      new ReassignOwnerPostingsService(
          new ReassignOwnerPostingsService.Stores(f.store, f.successions),
          f.successions,
          f.change,
          f.clock());

  private JobPostingView companyPosting() {
    JobPostingView posting = JobStates.published(f);
    f.successions.companiesByPosting.put(posting.posting().id(), company);
    return posting;
  }

  private void withBackup() {
    f.successions.plans.put(
        f.owner, new SuccessionPort.Plan(Optional.of(company), Optional.of(backup)));
    f.successions.receivers.add(backup);
  }

  private AccountId ownerOf(JobPostingView view) {
    return f.store.postings.get(view.posting().id()).recruiterAccountId();
  }

  private JobStatus statusOf(JobPostingView view) {
    return f.store.postings.get(view.posting().id()).status();
  }

  @Test
  void aNewPostingIsTaggedWithTheCompanyOfItsOwner() {
    withBackup();

    JobPostingView draft = f.draft();

    assertThat(f.successions.companiesByPosting).containsEntry(draft.posting().id(), company);
  }

  @Test
  void requestingDeletionMovesTheCompanyPostingsAndCancellingReturnsThem() {
    JobPostingView inCompany = companyPosting();
    JobPostingView personal = JobStates.published(f);
    withBackup();
    f.successions.standings.put(f.owner, SuccessionPort.Standing.PENDING_DELETION);

    Result moved = reassign.execute(new ReassignOwnerPostingsCommand.DeletionStateChanged(f.owner));

    assertThat(moved.transferred()).isOne();
    assertThat(ownerOf(inCompany)).isEqualTo(backup);
    assertThat(ownerOf(personal)).isEqualTo(f.owner);
    f.successions.standings.put(f.owner, SuccessionPort.Standing.ACTIVE);

    Result back = reassign.execute(new ReassignOwnerPostingsCommand.DeletionStateChanged(f.owner));

    assertThat(back.returned()).isOne();
    assertThat(ownerOf(inCompany)).isEqualTo(f.owner);
    assertThat(f.successions.notices).containsExactly("POSTINGS_RECEIVED", "POSTINGS_RETURNED");
  }

  // De nivel disparado: un «pidió» que llega tras cancelar no traspasa nada.
  @Test
  void aLateEventAfterCancellingOrAnonymizingMovesNothing() {
    companyPosting();
    withBackup();

    assertThat(reassign.execute(new ReassignOwnerPostingsCommand.DeletionStateChanged(f.owner)))
        .isEqualTo(new Result(0, 0, 0));
    f.successions.standings.put(f.owner, SuccessionPort.Standing.GONE);
    assertThat(reassign.execute(new ReassignOwnerPostingsCommand.DeletionStateChanged(f.owner)))
        .isEqualTo(new Result(0, 0, 0));
  }

  @Test
  void anonymizingMovesWhatIsLeftAndClosesTheRestWithTheirEvents() {
    JobPostingView inCompany = companyPosting();
    JobPostingView personal = JobStates.published(f);
    JobPostingView draft = f.draft();
    withBackup();
    f.events.clear();

    Result result = reassign.execute(new ReassignOwnerPostingsCommand.Anonymized(f.owner));

    assertThat(result).isEqualTo(new Result(1, 0, 1));
    assertThat(statusOf(inCompany)).isEqualTo(JobStatus.PUBLISHED);
    assertThat(statusOf(personal)).isEqualTo(JobStatus.CLOSED);
    assertThat(statusOf(draft)).isEqualTo(JobStatus.DRAFT);
    assertThat(f.eventTypes()).containsExactly(JobPostingEvents.CLOSED);
  }

  @Test
  void leavingTheCompanyMovesToTheBackupOrClosesOnlyTheCompanyPostings() {
    JobPostingView inCompany = companyPosting();
    JobPostingView personal = JobStates.published(f);
    f.successions.receivers.add(backup);

    Result moved =
        reassign.execute(
            new ReassignOwnerPostingsCommand.LeftCompany(f.owner, company, Optional.of(backup)));

    assertThat(moved.transferred()).isOne();
    assertThat(ownerOf(inCompany)).isEqualTo(backup);
    JobPostingView another = companyPosting();
    f.successions.receivers.clear();

    // El respaldo ya no puede recibir: se cierran las de la empresa, no las personales.
    Result closed =
        reassign.execute(
            new ReassignOwnerPostingsCommand.LeftCompany(f.owner, company, Optional.of(backup)));

    assertThat(closed.closed()).isOne();
    assertThat(statusOf(another)).isEqualTo(JobStatus.CLOSED);
    assertThat(statusOf(personal)).isEqualTo(JobStatus.PUBLISHED);
    assertThat(f.successions.notices).contains("POSTINGS_RECEIVED", "POSTINGS_CLOSED");
  }

  @Test
  void theConsumerTurnsEachEventIntoItsCommand() {
    List<ReassignOwnerPostingsCommand> commands = new ArrayList<>();
    var consumer =
        new OwnerAccountEventsConsumer(
            command -> {
              commands.add(command);
              return null;
            });
    AccountId account = f.owner;
    String left =
        "{\"accountId\":\""
            + account
            + "\",\"companyId\":\""
            + company
            + "\",\"backupId\":\""
            + backup
            + "\"}";

    consumer.consume(event("account.deletion_requested", "{}"));
    consumer.consume(event("account.anonymized", "{}"));
    consumer.consume(event("company.member_left", left));
    consumer.consume(event("company.member_left", "{\"companyId\":\"" + company + "\"}"));
    consumer.consume(event("company.member_left", "no es json"));

    assertThat(commands)
        .containsExactly(
            new ReassignOwnerPostingsCommand.DeletionStateChanged(account),
            new ReassignOwnerPostingsCommand.Anonymized(account),
            new ReassignOwnerPostingsCommand.LeftCompany(account, company, Optional.of(backup)),
            new ReassignOwnerPostingsCommand.LeftCompany(account, company, Optional.empty()));
    assertThat(consumer.handles("account.deletion_cancelled")).isTrue();
    assertThat(consumer.handles("job.posting_closed")).isFalse();
    assertThat(consumer.name()).isEqualTo("job-reassign-owner-postings");
  }

  private OutboxEvent event(String type, String payload) {
    return new OutboxEvent(
        UUID.randomUUID(), "account", f.owner.value(), 1, type, 1, payload, null);
  }
}
