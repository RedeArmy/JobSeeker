package com.usac.jobseeker.ats.application.usecase.listapplicationnotes;

import com.usac.jobseeker.ats.domain.model.ApplicationNote;
import java.util.List;

public interface ListApplicationNotesUseCase {

  /** De la más antigua a la más reciente; vacío si no hay ninguna. */
  List<ApplicationNote> execute(ListApplicationNotesQuery query);
}
