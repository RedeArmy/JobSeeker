package com.usac.jobseeker.ats.application.usecase.bulkchangeapplications;

import com.usac.jobseeker.ats.domain.model.PipelineStage;
import com.usac.jobseeker.ats.domain.model.RejectionReason;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Una acción sobre varias postulaciones de **una** vacante (REQ-R-05). Cada postulación lleva la
 * versión que el reclutador leyó: la acción se aplica a cada una como si fuera sola.
 */
public record BulkChangeApplicationsCommand(
    AccountId recruiter, UUID jobPostingId, Action action, List<Item> items) {

  /** El tope de postulaciones por petición (tdd/wave-2-completion.md §4). */
  public static final int MAX_ITEMS = 50;

  public BulkChangeApplicationsCommand {
    Objects.requireNonNull(recruiter, "recruiter");
    Objects.requireNonNull(jobPostingId, "jobPostingId");
    Objects.requireNonNull(action, "action");
    items = items == null ? List.of() : List.copyOf(items);
  }

  /** Una postulación y la versión que se leyó. */
  public record Item(UUID applicationId, long expectedVersion) {
    public Item {
      Objects.requireNonNull(applicationId, "applicationId");
    }
  }

  /** Lo que se hace con todas. */
  public sealed interface Action {

    /** Mover a una columna pública, sin estado interno. */
    record Move(PipelineStage stage) implements Action {
      public Move {
        Objects.requireNonNull(stage, "stage");
      }
    }

    /** Descartar con un motivo del catálogo (D5). */
    record Reject(RejectionReason reason) implements Action {
      public Reject {
        Objects.requireNonNull(reason, "reason");
      }
    }
  }
}
