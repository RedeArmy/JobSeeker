package com.usac.jobseeker.cv.application.usecase.generatemycv;

import com.usac.jobseeker.common.application.features.FeatureFlags;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.support.CvBrand;
import com.usac.jobseeker.cv.application.support.CvDocuments;
import com.usac.jobseeker.cv.application.support.CvPdfRendererPort;
import com.usac.jobseeker.cv.application.usecase.getmycandidateprofile.CandidateCollectionsReadPort;
import com.usac.jobseeker.cv.application.usecase.getmycandidateprofile.CandidateProfileReadPort;
import com.usac.jobseeker.cv.application.usecase.getmyprofessionalprofile.ProfessionalProfileReadPort;
import com.usac.jobseeker.cv.application.usecase.getmyprofessionalprofile.ProfileCollectionsReadPort;
import com.usac.jobseeker.cv.application.usecase.saveprofessionalprofile.CandidateCapabilityPort;
import com.usac.jobseeker.cv.domain.model.CandidateCollections;
import com.usac.jobseeker.cv.domain.model.CandidateProfile;
import com.usac.jobseeker.cv.domain.model.ProfessionalProfile;
import java.util.Objects;
import java.util.Optional;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Lee el perfil y lo entrega
 * al renderizador, sin escribir nada. El CV propio lleva el contacto porque su dueño es quien lo
 * pide. Ni el log ni la métrica llevan el contenido (BR-DATA-01).
 */
public class GenerateMyCvService implements GenerateMyCvUseCase {

  private static final String USE_CASE = "generate_my_cv";

  private final CandidateCapabilityPort capabilities;
  private final ProfessionalProfileReadPort professionals;
  private final ProfileCollectionsReadPort collections;
  private final CandidateProfileReadPort candidates;
  private final CandidateCollectionsReadPort candidateCollections;
  private final CvPdfRendererPort renderer;
  private final FeatureFlagsPort flags;
  private final UseCaseMetricsPort metrics;

  @SuppressWarnings({
    "PMD.ExcessiveParameterList",
    "java:S107"
  }) // un puerto por colaborador, sin fachada propia
  public GenerateMyCvService(
      CandidateCapabilityPort capabilities,
      ProfessionalProfileReadPort professionals,
      ProfileCollectionsReadPort collections,
      CandidateProfileReadPort candidates,
      CandidateCollectionsReadPort candidateCollections,
      CvPdfRendererPort renderer,
      FeatureFlagsPort flags,
      UseCaseMetricsPort metrics) {
    this.capabilities = Objects.requireNonNull(capabilities, "capabilities");
    this.professionals = Objects.requireNonNull(professionals, "professionals");
    this.collections = Objects.requireNonNull(collections, "collections");
    this.candidates = Objects.requireNonNull(candidates, "candidates");
    this.candidateCollections =
        Objects.requireNonNull(candidateCollections, "candidateCollections");
    this.renderer = Objects.requireNonNull(renderer, "renderer");
    this.flags = Objects.requireNonNull(flags, "flags");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
  }

  @Override
  @Transactional(readOnly = true)
  public GeneratedCv execute(AccountId account) {
    if (!capabilities.isCandidate(account)) {
      metrics.count(USE_CASE, "forbidden");
      throw new ForbiddenCapabilityException();
    }
    // ADR-0033: mientras la función se valida, generar no existe para quien no la tiene.
    if (!flags.isEnabledFor(FeatureFlags.CV_GENERATOR, account)) {
      metrics.count(USE_CASE, "disabled");
      throw new NotFoundException();
    }
    ProfessionalProfile professional =
        professionals
            .findByAccountId(account)
            .orElseThrow(
                () -> {
                  metrics.count(USE_CASE, "no_profile");
                  return new NotFoundException();
                });
    Optional<CandidateProfile> candidate = candidates.findByAccountId(account);
    CandidateCollections candidateItems =
        candidate
            .map(c -> candidateCollections.findByProfileId(c.id()))
            .orElseGet(CandidateCollections::empty);
    byte[] pdf =
        renderer.render(
            CvDocuments.of(
                professional,
                collections.findByProfileId(professional.id()),
                candidate,
                candidateItems,
                true),
            CvBrand.plain());
    metrics.count(USE_CASE, "generated");
    return new GeneratedCv(pdf, "CV " + professional.identity().fullName() + ".pdf");
  }
}
