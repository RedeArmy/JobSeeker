package com.usac.jobseeker.auth.application.usecase.listrecruiters;

import java.util.List;

/** Una página, de la que lleva más tiempo esperando a la más reciente. */
public record RecruiterPage(List<RecruiterSummary> items, boolean hasNext) {
  public RecruiterPage {
    items = List.copyOf(items);
  }
}
