package com.usac.jobseeker.cv.application.usecase.resolveskills;

import java.util.List;
import java.util.Objects;

/** Los textos de habilidad a enlazar, tal como los escribió la persona. */
public record ResolveSkillsQuery(List<String> names) {

  public ResolveSkillsQuery {
    names = List.copyOf(Objects.requireNonNull(names, "names"));
  }
}
