package com.usac.jobseeker.cv.application.usecase.renderbrandedcv;

import com.usac.jobseeker.common.application.features.FeatureFlags;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.cv.application.support.CvBrand;
import com.usac.jobseeker.cv.application.support.CvDocuments;
import com.usac.jobseeker.cv.application.support.CvPdfRendererPort;
import com.usac.jobseeker.cv.application.support.Stamp;
import com.usac.jobseeker.cv.application.usecase.generatemycv.GeneratedCv;
import com.usac.jobseeker.cv.application.usecase.getmycandidateprofile.CandidateCollectionsReadPort;
import com.usac.jobseeker.cv.application.usecase.getmycandidateprofile.CandidateProfileReadPort;
import com.usac.jobseeker.cv.application.usecase.getmyprofessionalprofile.ProfessionalProfileReadPort;
import com.usac.jobseeker.cv.application.usecase.getmyprofessionalprofile.ProfileCollectionsReadPort;
import com.usac.jobseeker.cv.application.usecase.managerecruitertemplates.RecruiterTemplateStorePort;
import com.usac.jobseeker.cv.application.usecase.saverecruiterprofile.RecruiterCapabilityPort;
import com.usac.jobseeker.cv.domain.model.CandidateProfile;
import com.usac.jobseeker.cv.domain.model.ProfessionalProfile;
import com.usac.jobseeker.cv.domain.model.RecruiterTemplate;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). El CV de marca se arma del
 * perfil **sin alterarlo** (BR-CVGEN-02) y **sin foto ni datos de búsqueda de empleo**; el contacto
 * solo si el reclutador lo pidió (BR-CVGEN-04). La plantilla ajena no existe (BR-CVGEN-01). La
 * exportación se registra en la misma transacción que la lectura, y nunca se guarda el PDF.
 */
public class RenderBrandedCvService implements RenderBrandedCvUseCase {

  private static final Logger LOG = LoggerFactory.getLogger(RenderBrandedCvService.class);
  private static final String USE_CASE = "render_branded_cv";

  private final RecruiterCapabilityPort capabilities;
  private final RecruiterTemplateStorePort templates;
  private final ProfessionalProfileReadPort professionals;
  private final ProfileCollectionsReadPort collections;
  private final CandidateProfileReadPort candidates;
  private final CandidateCollectionsReadPort candidateCollections;
  private final BrandedCvExportStorePort exports;
  private final CvPdfRendererPort renderer;
  private final FeatureFlagsPort flags;
  private final UseCaseMetricsPort metrics;
  private final Stamp stamp;

  @SuppressWarnings({
    "PMD.ExcessiveParameterList",
    "java:S107"
  }) // un puerto por colaborador, sin fachada propia
  public RenderBrandedCvService(
      RecruiterCapabilityPort capabilities,
      RecruiterTemplateStorePort templates,
      ProfessionalProfileReadPort professionals,
      ProfileCollectionsReadPort collections,
      CandidateProfileReadPort candidates,
      CandidateCollectionsReadPort candidateCollections,
      BrandedCvExportStorePort exports,
      CvPdfRendererPort renderer,
      FeatureFlagsPort flags,
      UseCaseMetricsPort metrics,
      Stamp stamp) {
    this.capabilities = Objects.requireNonNull(capabilities, "capabilities");
    this.templates = Objects.requireNonNull(templates, "templates");
    this.professionals = Objects.requireNonNull(professionals, "professionals");
    this.collections = Objects.requireNonNull(collections, "collections");
    this.candidates = Objects.requireNonNull(candidates, "candidates");
    this.candidateCollections =
        Objects.requireNonNull(candidateCollections, "candidateCollections");
    this.exports = Objects.requireNonNull(exports, "exports");
    this.renderer = Objects.requireNonNull(renderer, "renderer");
    this.flags = Objects.requireNonNull(flags, "flags");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.stamp = Objects.requireNonNull(stamp, "stamp");
  }

  @Override
  @Transactional
  public GeneratedCv execute(RenderBrandedCvCommand command) {
    if (!capabilities.isRecruiter(command.recruiter())) {
      metrics.count(USE_CASE, "forbidden");
      throw new ForbiddenCapabilityException();
    }
    if (!flags.isEnabledFor(FeatureFlags.CV_GENERATOR, command.recruiter())) {
      metrics.count(USE_CASE, "disabled");
      throw new NotFoundException();
    }
    RecruiterTemplate template =
        templates
            .findOwned(command.recruiter(), command.templateId())
            .orElseThrow(() -> notFound("template"));
    ProfessionalProfile professional =
        professionals
            .findByAccountId(command.candidate())
            .orElseThrow(() -> notFound("no_profile"));
    CandidateProfile candidate =
        candidates.findByAccountId(command.candidate()).orElseThrow(() -> notFound("no_profile"));
    byte[] pdf =
        renderer.render(
            CvDocuments.of(
                professional,
                collections.findByProfileId(professional.id()),
                java.util.Optional.of(candidate),
                candidateCollections.findByProfileId(candidate.id()),
                command.includeContact()),
            new CvBrand(
                template.branding().displayName(),
                template.branding().primaryColor(),
                template.branding().secondaryColor(),
                template.branding().footer(),
                template.logo(),
                template.logoType()));
    exports.insert(
        stamp.ids().get(),
        template.id(),
        command.recruiter(),
        candidate.id(),
        command.includeContact(),
        stamp.clock().instant());
    metrics.count(USE_CASE, command.includeContact() ? "with_contact" : "without_contact");
    LOG.info("event=branded_cv_exported Se generó un CV de marca");
    return new GeneratedCv(pdf, "CV " + professional.identity().fullName() + ".pdf");
  }

  private NotFoundException notFound(String outcome) {
    metrics.count(USE_CASE, outcome);
    return new NotFoundException();
  }
}
