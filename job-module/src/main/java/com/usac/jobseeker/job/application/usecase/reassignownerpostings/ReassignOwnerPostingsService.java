package com.usac.jobseeker.job.application.usecase.reassignownerpostings;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.support.JobChange;
import com.usac.jobseeker.job.application.support.JobPostingStorePort;
import com.usac.jobseeker.job.application.support.PostingTransferPort;
import com.usac.jobseeker.job.application.support.SuccessionPort;
import com.usac.jobseeker.job.domain.event.JobPostingEvents;
import com.usac.jobseeker.job.domain.model.Initiator;
import com.usac.jobseeker.job.domain.model.JobPosting;
import com.usac.jobseeker.job.domain.model.JobStatus;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Qué pasa con las vacantes
 * de quien se va (BR-JOB-23 a 25): al pedir la eliminación pasan al respaldo; al cancelar vuelven;
 * al anonimizar o salir de la empresa pasan al respaldo y, sin él, las publicadas se cierran.
 *
 * <p>De nivel disparado (ADR-0016): para la eliminación mira el estado actual de la cuenta y no el
 * evento, así que un «pidió» que llega tarde, tras cancelar, no traspasa nada. Repetirlo no cambia
 * nada, porque solo toca lo que sigue siendo del titular.
 */
public class ReassignOwnerPostingsService implements ReassignOwnerPostingsUseCase {

  private static final Logger LOG = LoggerFactory.getLogger(ReassignOwnerPostingsService.class);
  private static final String USE_CASE = "reassign_owner_postings";

  private final Stores stores;
  private final SuccessionPort succession;
  private final JobChange change;
  private final Clock clock;

  public ReassignOwnerPostingsService(
      Stores stores, SuccessionPort succession, JobChange change, Clock clock) {
    this.stores = Objects.requireNonNull(stores, "stores");
    this.succession = Objects.requireNonNull(succession, "succession");
    this.change = Objects.requireNonNull(change, "change");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  @Transactional
  public Result execute(ReassignOwnerPostingsCommand command) {
    Instant now = clock.instant();
    Result result =
        switch (command) {
          case ReassignOwnerPostingsCommand.DeletionStateChanged changed ->
              onDeletionState(changed.owner(), now);
          case ReassignOwnerPostingsCommand.Anonymized anonymized ->
              onAnonymized(anonymized.owner(), now);
          case ReassignOwnerPostingsCommand.LeftCompany left -> onLeft(left, now);
        };
    change.done(USE_CASE, outcomeOf(result));
    if (!result.equals(Result.NOTHING)) {
      LOG.info(
          "event=owner_postings_reassigned transferred={} returned={} closed={} Vacantes"
              + " reasignadas",
          result.transferred(),
          result.returned(),
          result.closed());
    }
    return result;
  }

  private Result onDeletionState(AccountId owner, Instant now) {
    return switch (succession.standing(owner)) {
      case PENDING_DELETION ->
          new Result(transferToBackup(owner, PostingTransferPort.Reason.DELETION, now), 0, 0);
      case ACTIVE -> {
        int returned = stores.transfers().revertDeletionTransfers(owner, now);
        if (returned > 0) {
          succession.notify(owner, "POSTINGS_RETURNED");
        }
        yield new Result(0, returned, 0);
      }
      // Ya anonimizada: lo resuelve su propio evento.
      case GONE -> Result.NOTHING;
    };
  }

  // Lo que no se hubiera traspasado al pedirla (p. ej. un respaldo aceptado durante la gracia), y
  // después se cierran las publicadas que sigan siendo suyas (BR-JOB-23).
  private Result onAnonymized(AccountId owner, Instant now) {
    int transferred = transferToBackup(owner, PostingTransferPort.Reason.DELETION, now);
    return new Result(transferred, 0, close(stores.postings().findPublishedOwnedBy(owner), now));
  }

  private Result onLeft(ReassignOwnerPostingsCommand.LeftCompany left, Instant now) {
    Optional<AccountId> backup =
        left.backup().filter(b -> succession.canReceive(b, left.companyId()));
    if (backup.isPresent()) {
      int moved =
          stores
              .transfers()
              .transfer(
                  left.owner(),
                  backup.get(),
                  left.companyId(),
                  PostingTransferPort.Reason.LEFT_COMPANY,
                  now);
      if (moved > 0) {
        succession.notify(backup.get(), "POSTINGS_RECEIVED");
      }
      return new Result(moved, 0, 0);
    }
    int closed =
        close(stores.transfers().findPublishedOfCompany(left.owner(), left.companyId()), now);
    if (closed > 0) {
      succession.notify(left.owner(), "POSTINGS_CLOSED");
    }
    return new Result(0, 0, closed);
  }

  private int transferToBackup(AccountId owner, PostingTransferPort.Reason reason, Instant now) {
    SuccessionPort.Plan plan = succession.plan(owner);
    if (plan.companyId().isEmpty() || plan.backup().isEmpty()) {
      return 0;
    }
    AccountId backup = plan.backup().get();
    int moved = stores.transfers().transfer(owner, backup, plan.companyId().get(), reason, now);
    if (moved > 0) {
      succession.notify(backup, "POSTINGS_RECEIVED");
    }
    return moved;
  }

  private int close(List<JobPosting> published, Instant now) {
    for (JobPosting posting : published) {
      // Cerrar no exige requisitos, así que el tercer argumento no aplica.
      JobPosting closed = posting.transition(JobStatus.CLOSED, Initiator.SYSTEM, true, now);
      change.save(USE_CASE, closed, posting.version());
      change.publish(closed, JobPostingEvents.CLOSED);
    }
    return published.size();
  }

  private static String outcomeOf(Result result) {
    if (result.transferred() > 0) {
      return "transferred";
    }
    if (result.returned() > 0) {
      return "returned";
    }
    return result.closed() > 0 ? "closed" : "nothing";
  }

  /** Las dos caras del almacén de vacantes que usa. */
  public record Stores(JobPostingStorePort postings, PostingTransferPort transfers) {}
}
