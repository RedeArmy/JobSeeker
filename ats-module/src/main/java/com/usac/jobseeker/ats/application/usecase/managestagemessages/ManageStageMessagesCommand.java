package com.usac.jobseeker.ats.application.usecase.managestagemessages;

import com.usac.jobseeker.ats.domain.model.PipelineStage;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;
import java.util.UUID;

/** Dejar, cambiar o quitar el mensaje de una columna de una vacante propia. */
public sealed interface ManageStageMessagesCommand {

  AccountId recruiter();

  UUID jobPostingId();

  PipelineStage stage();

  private static void requireBase(AccountId recruiter, UUID jobPostingId, PipelineStage stage) {
    Objects.requireNonNull(recruiter, "recruiter");
    Objects.requireNonNull(jobPostingId, "jobPostingId");
    Objects.requireNonNull(stage, "stage");
  }

  record Set(AccountId recruiter, UUID jobPostingId, PipelineStage stage, String body)
      implements ManageStageMessagesCommand {
    public Set {
      ManageStageMessagesCommand.requireBase(recruiter, jobPostingId, stage);
    }
  }

  record Clear(AccountId recruiter, UUID jobPostingId, PipelineStage stage)
      implements ManageStageMessagesCommand {
    public Clear {
      ManageStageMessagesCommand.requireBase(recruiter, jobPostingId, stage);
    }
  }
}
