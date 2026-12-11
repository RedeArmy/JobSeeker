package com.usac.jobseeker.ats.infrastructure.adapter.out.cv;

import com.usac.jobseeker.ats.application.support.BrandedCvPort;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.usecase.generatemycv.GeneratedCv;
import com.usac.jobseeker.cv.application.usecase.listrecruitertemplates.ListRecruiterTemplatesUseCase;
import com.usac.jobseeker.cv.application.usecase.renderbrandedcv.RenderBrandedCvCommand;
import com.usac.jobseeker.cv.application.usecase.renderbrandedcv.RenderBrandedCvUseCase;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Pide a `cv` el CV de marca y la lista de plantillas con sus casos de uso públicos (ARCH-04):
 * `ats` nunca nombra otro tipo de `cv` fuera de este adaptador.
 */
@Component
public class CvBrandedCv implements BrandedCvPort {

  private final RenderBrandedCvUseCase renderer;
  private final ListRecruiterTemplatesUseCase templates;

  public CvBrandedCv(RenderBrandedCvUseCase render, ListRecruiterTemplatesUseCase templates) {
    this.renderer = render;
    this.templates = templates;
  }

  @Override
  public Rendered render(
      AccountId recruiter, UUID templateId, AccountId candidate, boolean includeContact) {
    GeneratedCv cv =
        renderer.execute(
            new RenderBrandedCvCommand(recruiter, templateId, candidate, includeContact));
    return new Rendered(cv.content(), cv.fileName());
  }

  @Override
  public List<Template> templatesOf(AccountId recruiter) {
    return templates.execute(recruiter).stream().map(t -> new Template(t.id(), t.name())).toList();
  }
}
