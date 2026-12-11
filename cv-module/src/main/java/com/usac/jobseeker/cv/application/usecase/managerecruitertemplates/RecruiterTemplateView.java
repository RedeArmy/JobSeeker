package com.usac.jobseeker.cv.application.usecase.managerecruitertemplates;

import com.usac.jobseeker.cv.domain.model.RecruiterTemplate;
import java.time.Instant;
import java.util.UUID;

/** Una plantilla como la ve su dueño; el logo se descarga aparte, nunca viaja aquí. */
public record RecruiterTemplateView(
    UUID id,
    String name,
    String displayName,
    String primaryColor,
    String secondaryColor,
    String footer,
    boolean hasLogo,
    long version,
    Instant updatedAt) {

  public static RecruiterTemplateView of(RecruiterTemplate t) {
    return new RecruiterTemplateView(
        t.id(),
        t.branding().name(),
        t.branding().displayName(),
        t.branding().primaryColor(),
        t.branding().secondaryColor(),
        t.branding().footer(),
        t.hasLogo(),
        t.version(),
        t.updatedAt());
  }
}
