package com.usac.jobseeker.ats.application.usecase.manageapplicationnotes;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;
import java.util.UUID;

/** Lo que el reclutador puede hacer con las notas de una postulación. Sale del token. */
public sealed interface ManageApplicationNotesCommand {

  AccountId recruiter();

  UUID applicationId();

  /** Comprobación común: quién actúa y sobre qué postulación. */
  private static void requireBase(AccountId recruiter, UUID applicationId) {
    Objects.requireNonNull(recruiter, "recruiter");
    Objects.requireNonNull(applicationId, "applicationId");
  }

  record Add(AccountId recruiter, UUID applicationId, String body)
      implements ManageApplicationNotesCommand {
    public Add {
      ManageApplicationNotesCommand.requireBase(recruiter, applicationId);
    }
  }

  record Edit(AccountId recruiter, UUID applicationId, UUID noteId, String body)
      implements ManageApplicationNotesCommand {
    public Edit {
      ManageApplicationNotesCommand.requireBase(recruiter, applicationId);
      Objects.requireNonNull(noteId, "noteId");
    }
  }

  record Remove(AccountId recruiter, UUID applicationId, UUID noteId)
      implements ManageApplicationNotesCommand {
    public Remove {
      ManageApplicationNotesCommand.requireBase(recruiter, applicationId);
      Objects.requireNonNull(noteId, "noteId");
    }
  }
}
