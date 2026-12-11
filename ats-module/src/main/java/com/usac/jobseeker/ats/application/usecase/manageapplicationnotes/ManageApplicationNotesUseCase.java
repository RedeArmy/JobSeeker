package com.usac.jobseeker.ats.application.usecase.manageapplicationnotes;

import com.usac.jobseeker.ats.domain.model.ApplicationNote;
import java.util.List;

/** Gestiona las notas internas de una postulación y devuelve todas las que quedan. */
public interface ManageApplicationNotesUseCase {

  List<ApplicationNote> execute(ManageApplicationNotesCommand command);
}
