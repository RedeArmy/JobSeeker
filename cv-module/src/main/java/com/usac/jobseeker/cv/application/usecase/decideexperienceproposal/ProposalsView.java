package com.usac.jobseeker.cv.application.usecase.decideexperienceproposal;

import com.usac.jobseeker.cv.domain.model.Experience;
import com.usac.jobseeker.cv.domain.model.ExperienceProposal;
import java.util.List;

/** Las propuestas pendientes y los puestos activos sobre los que se pregunta si siguen. */
public record ProposalsView(List<ExperienceProposal> proposals, List<Experience> active) {

  public ProposalsView {
    proposals = List.copyOf(proposals);
    active = List.copyOf(active);
  }
}
