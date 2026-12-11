package com.usac.jobseeker.job.application.usecase.managesavedjobsearches;

import com.usac.jobseeker.job.domain.model.SavedJobSearch;
import java.util.List;

/** Gestiona las búsquedas guardadas y devuelve todas las de la cuenta. */
public interface ManageSavedJobSearchesUseCase {

  List<SavedJobSearch> execute(ManageSavedJobSearchesCommand command);
}
