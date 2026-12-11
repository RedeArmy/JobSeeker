package com.usac.jobseeker.cv.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.application.features.FeatureFlags;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.support.CvBrand;
import com.usac.jobseeker.cv.application.support.CvDocument;
import com.usac.jobseeker.cv.application.support.Stamp;
import com.usac.jobseeker.cv.application.usecase.getmyprofessionalprofile.ProfileCollectionsReadPort;
import com.usac.jobseeker.cv.application.usecase.managerecruitertemplates.RecruiterTemplateStorePort;
import com.usac.jobseeker.cv.application.usecase.renderbrandedcv.RenderBrandedCvCommand;
import com.usac.jobseeker.cv.application.usecase.renderbrandedcv.RenderBrandedCvService;
import com.usac.jobseeker.cv.domain.model.CandidateCollections;
import com.usac.jobseeker.cv.domain.model.CandidateDetails;
import com.usac.jobseeker.cv.domain.model.CandidateProfile;
import com.usac.jobseeker.cv.domain.model.CandidateProfileId;
import com.usac.jobseeker.cv.domain.model.ProfessionalIdentity;
import com.usac.jobseeker.cv.domain.model.ProfessionalProfile;
import com.usac.jobseeker.cv.domain.model.ProfessionalProfileId;
import com.usac.jobseeker.cv.domain.model.ProfileCollections;
import com.usac.jobseeker.cv.domain.model.RecruiterTemplate;
import com.usac.jobseeker.cv.domain.model.TemplateBranding;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * BR-CVGEN-01, 02 y 04: la plantilla es del reclutador, el perfil no se altera y el contacto se
 * pide.
 */
class RenderBrandedCvTest {

  private static final Instant NOW = Instant.parse("2026-12-11T10:00:00Z");

  private final AccountId recruiter = new AccountId(UUID.randomUUID());
  private final AccountId stranger = new AccountId(UUID.randomUUID());
  private final AccountId candidateAccount = new AccountId(UUID.randomUUID());
  private final Set<AccountId> recruiters = new HashSet<>(Set.of(recruiter, stranger));
  private final List<CvDocument> documents = new ArrayList<>();
  private final List<CvBrand> brands = new ArrayList<>();
  private final List<String> exports = new ArrayList<>();
  private boolean flagOn = true;
  private boolean hasProfessional = true;
  private boolean hasCandidate = true;

  private final RecruiterTemplate template =
      new RecruiterTemplate(
          UUID.randomUUID(),
          recruiter,
          TemplateBranding.of("Mi agencia", "Agencia Sol", "#112233", "#445566", "Confidencial"),
          new byte[] {9, 9},
          "image/png",
          1,
          NOW,
          NOW);

  private final FeatureFlagsPort flags =
      new FeatureFlagsPort() {
        @Override
        public boolean isEnabled(String flag) {
          return flagOn;
        }

        @Override
        public boolean isEnabledFor(String flag, AccountId id) {
          return flagOn && FeatureFlags.CV_GENERATOR.equals(flag);
        }
      };

  private final RecruiterTemplateStorePort templates =
      new RecruiterTemplateStorePort() {
        @Override
        public List<RecruiterTemplate> findByOwner(AccountId who) {
          return List.of();
        }

        @Override
        public Optional<RecruiterTemplate> findOwned(AccountId who, UUID id) {
          return Optional.of(template)
              .filter(t -> t.recruiterAccountId().equals(who) && t.id().equals(id));
        }

        @Override
        public boolean insertIfUnderLimit(RecruiterTemplate t, int limit) {
          return false;
        }

        @Override
        public boolean updateIfVersion(RecruiterTemplate t, long expected) {
          return false;
        }

        @Override
        public boolean replaceLogo(AccountId who, UUID id, byte[] logo, String type, Instant now) {
          return false;
        }

        @Override
        public boolean delete(AccountId who, UUID id) {
          return false;
        }
      };

  private ProfessionalProfile professional() {
    return ProfessionalProfile.create(
        new ProfessionalProfileId(UUID.randomUUID()),
        candidateAccount,
        ProfessionalIdentity.of("Luis Gómez", "Analista", "Bio"),
        NOW);
  }

  private CandidateProfile candidate() {
    return CandidateProfile.create(
        new CandidateProfileId(UUID.randomUUID()),
        candidateAccount,
        CandidateDetails.of(
            "luis@example.test", "555", "GT", null, null, false, null, null, null, null),
        NOW);
  }

  private final RenderBrandedCvService service =
      new RenderBrandedCvService(
          recruiters::contains,
          templates,
          account -> hasProfessional ? Optional.of(professional()) : Optional.empty(),
          (ProfileCollectionsReadPort) profile -> ProfileCollections.empty(),
          account -> hasCandidate ? Optional.of(candidate()) : Optional.empty(),
          profile -> CandidateCollections.empty(),
          (id, templateId, who, profile, contact, now) -> exports.add(who.value() + ":" + contact),
          (document, brand) -> {
            documents.add(document);
            brands.add(brand);
            return new byte[] {'%', 'P', 'D', 'F'};
          },
          flags,
          (useCase, outcome) -> {},
          new Stamp(Clock.fixed(NOW, ZoneOffset.UTC), UUID::randomUUID));

  private RenderBrandedCvCommand command(boolean contact) {
    return new RenderBrandedCvCommand(recruiter, template.id(), candidateAccount, contact);
  }

  // BR-CVGEN-04: sin contacto por omisión, y la exportación queda registrada.
  @Test
  void theCvHasNoContactUnlessAskedAndEachExportIsRecorded() {
    var plain = service.execute(command(false));
    var withContact = service.execute(command(true));

    assertThat(plain.fileName()).isEqualTo("CV Luis Gómez.pdf");
    assertThat(documents.get(0).contactEmail()).isNull();
    assertThat(documents.get(0).contactPhone()).isNull();
    assertThat(documents.get(1).contactEmail()).isEqualTo("luis@example.test");
    assertThat(withContact.content()).isEqualTo(new byte[] {'%', 'P', 'D', 'F'});
    assertThat(exports).containsExactly(recruiter.value() + ":false", recruiter.value() + ":true");
  }

  @Test
  void theBrandOfTheTemplateTravelsWithTheCv() {
    service.execute(command(false));

    CvBrand brand = brands.getFirst();
    assertThat(brand.displayName()).isEqualTo("Agencia Sol");
    assertThat(brand.primaryColor()).isEqualTo("#112233");
    assertThat(brand.footer()).isEqualTo("Confidencial");
    assertThat(brand.logo()).containsExactly(9, 9);
    assertThat(brand.logoMediaType()).isEqualTo("image/png");
  }

  // BR-CVGEN-01 y 03: la plantilla de otro no existe, y no se registra nada.
  @Test
  void aTemplateOfAnotherRecruiterIsNotFoundAndNothingIsRecorded() {
    var foreign = new RenderBrandedCvCommand(stranger, template.id(), candidateAccount, false);

    assertThatThrownBy(() -> service.execute(foreign)).isInstanceOf(NotFoundException.class);
    assertThat(exports).isEmpty();
    assertThat(documents).isEmpty();
  }

  // BR-DATA-05: un candidato anonimizado o sin perfil no se puede exportar.
  @Test
  void aCandidateWithoutAProfileOrAnonymizedIsNotFound() {
    hasProfessional = false;
    var input4 = command(false);
    assertThatThrownBy(() -> service.execute(input4)).isInstanceOf(NotFoundException.class);
    hasProfessional = true;
    hasCandidate = false;
    var input3 = command(false);
    assertThatThrownBy(() -> service.execute(input3)).isInstanceOf(NotFoundException.class);
    assertThat(exports).isEmpty();
  }

  @Test
  void withoutTheCapabilityOrTheFlagItIsRefused() {
    recruiters.clear();
    var input2 = command(false);
    assertThatThrownBy(() -> service.execute(input2))
        .isInstanceOf(ForbiddenCapabilityException.class);
    recruiters.add(recruiter);
    flagOn = false;
    var input1 = command(false);
    assertThatThrownBy(() -> service.execute(input1)).isInstanceOf(NotFoundException.class);
    assertThat(exports).isEmpty();
  }
}
