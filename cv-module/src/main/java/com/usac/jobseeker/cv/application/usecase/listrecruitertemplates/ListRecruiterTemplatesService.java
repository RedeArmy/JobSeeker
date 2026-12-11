package com.usac.jobseeker.cv.application.usecase.listrecruitertemplates;

import com.usac.jobseeker.common.application.features.FeatureFlags;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.usecase.managerecruitertemplates.RecruiterTemplateStorePort;
import com.usac.jobseeker.cv.application.usecase.managerecruitertemplates.RecruiterTemplateView;
import com.usac.jobseeker.cv.application.usecase.saverecruiterprofile.RecruiterCapabilityPort;
import java.util.List;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/** Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). */
public class ListRecruiterTemplatesService implements ListRecruiterTemplatesUseCase {

  private final RecruiterTemplateStorePort templates;
  private final RecruiterCapabilityPort capabilities;
  private final FeatureFlagsPort flags;

  public ListRecruiterTemplatesService(
      RecruiterTemplateStorePort templates,
      RecruiterCapabilityPort capabilities,
      FeatureFlagsPort flags) {
    this.templates = Objects.requireNonNull(templates, "templates");
    this.capabilities = Objects.requireNonNull(capabilities, "capabilities");
    this.flags = Objects.requireNonNull(flags, "flags");
  }

  @Override
  @Transactional(readOnly = true)
  public List<RecruiterTemplateView> execute(AccountId owner) {
    if (!capabilities.isRecruiter(owner)) {
      throw new ForbiddenCapabilityException();
    }
    if (!flags.isEnabledFor(FeatureFlags.CV_GENERATOR, owner)) {
      throw new NotFoundException();
    }
    return templates.findByOwner(owner).stream().map(RecruiterTemplateView::of).toList();
  }
}
