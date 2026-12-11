package com.usac.jobseeker.cv.application.usecase.saverecruiterprofile;

import com.usac.jobseeker.cv.domain.model.RecruiterDetails;
import java.util.List;

/** El perfil de reclutador tal como lo ve su dueño; `version` 0 si aún no existe. */
public record RecruiterProfileView(String company, List<String> specializations, long version) {

  public static final RecruiterProfileView NOT_CREATED =
      new RecruiterProfileView(null, List.of(), 0);

  public static RecruiterProfileView of(RecruiterDetails details, long version) {
    return new RecruiterProfileView(details.company(), details.specializations(), version);
  }
}
