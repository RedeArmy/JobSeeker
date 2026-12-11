package com.usac.jobseeker.ats.application.usecase.managesubstages;

import com.usac.jobseeker.ats.domain.model.PipelineStage;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Lo que el reclutador puede hacer con los estados internos de una vacante propia (REQ-R-01). El
 * reclutador sale del token, nunca del cuerpo.
 */
public sealed interface ManageSubstagesCommand {

  /** Quién actúa y sobre qué vacante: la base de todo comando. */
  private static void requireOwner(AccountId recruiter, UUID jobPostingId) {
    Objects.requireNonNull(recruiter, "recruiter");
    Objects.requireNonNull(jobPostingId, "jobPostingId");
  }

  AccountId recruiter();

  UUID jobPostingId();

  record Add(AccountId recruiter, UUID jobPostingId, PipelineStage stage, String name)
      implements ManageSubstagesCommand {
    public Add {
      ManageSubstagesCommand.requireOwner(recruiter, jobPostingId);
      Objects.requireNonNull(stage, "stage");
    }
  }

  record Rename(AccountId recruiter, UUID jobPostingId, UUID substageId, String name)
      implements ManageSubstagesCommand {
    public Rename {
      ManageSubstagesCommand.requireOwner(recruiter, jobPostingId);
      Objects.requireNonNull(substageId, "substageId");
    }
  }

  /** El orden nuevo de **todos** los estados de una columna. */
  record Reorder(AccountId recruiter, UUID jobPostingId, PipelineStage stage, List<UUID> orderedIds)
      implements ManageSubstagesCommand {
    public Reorder {
      ManageSubstagesCommand.requireOwner(recruiter, jobPostingId);
      Objects.requireNonNull(stage, "stage");
      orderedIds = orderedIds == null ? List.of() : List.copyOf(orderedIds);
    }
  }

  record Remove(AccountId recruiter, UUID jobPostingId, UUID substageId)
      implements ManageSubstagesCommand {
    public Remove {
      ManageSubstagesCommand.requireOwner(recruiter, jobPostingId);
      Objects.requireNonNull(substageId, "substageId");
    }
  }
}
