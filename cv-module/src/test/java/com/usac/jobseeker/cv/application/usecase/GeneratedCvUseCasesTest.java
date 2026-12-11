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
import com.usac.jobseeker.cv.application.usecase.generatemycv.GenerateMyCvService;
import com.usac.jobseeker.cv.application.usecase.generatemycv.GeneratedCv;
import com.usac.jobseeker.cv.application.usecase.getmycv.CvFileView;
import com.usac.jobseeker.cv.application.usecase.getmyprofessionalprofile.ProfileCollectionsReadPort;
import com.usac.jobseeker.cv.application.usecase.savegeneratedcv.SaveGeneratedCvService;
import com.usac.jobseeker.cv.application.usecase.uploadcv.UploadCvCommand;
import com.usac.jobseeker.cv.domain.model.CandidateCollections;
import com.usac.jobseeker.cv.domain.model.CandidateDetails;
import com.usac.jobseeker.cv.domain.model.CandidateLanguage;
import com.usac.jobseeker.cv.domain.model.CandidateProfile;
import com.usac.jobseeker.cv.domain.model.CandidateProfileId;
import com.usac.jobseeker.cv.domain.model.CandidateSkill;
import com.usac.jobseeker.cv.domain.model.LanguageProficiency;
import com.usac.jobseeker.cv.domain.model.ProfessionalIdentity;
import com.usac.jobseeker.cv.domain.model.ProfessionalProfile;
import com.usac.jobseeker.cv.domain.model.ProfessionalProfileId;
import com.usac.jobseeker.cv.domain.model.ProfileCollections;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** BR-CVGEN-05: el CV propio se arma desde el perfil y se guarda por el camino de una subida. */
class GeneratedCvUseCasesTest {

  private static final Instant NOW = Instant.parse("2026-12-11T10:00:00Z");

  private final AccountId account = new AccountId(UUID.randomUUID());
  private boolean candidate = true;
  private boolean flagOn = true;
  private boolean hasProfessional = true;
  private boolean hasCandidate = true;
  private final List<String> metrics = new ArrayList<>();
  private final List<CvDocument> rendered = new ArrayList<>();
  private final List<CvBrand> brands = new ArrayList<>();
  private final List<UploadCvCommand> uploads = new ArrayList<>();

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

  private ProfessionalProfile professional() {
    return ProfessionalProfile.create(
        new ProfessionalProfileId(UUID.randomUUID()),
        account,
        ProfessionalIdentity.of("Ana Pérez", "Ingeniera", "Resumen"),
        NOW);
  }

  private CandidateProfile candidateProfile() {
    return CandidateProfile.create(
        new CandidateProfileId(UUID.randomUUID()),
        account,
        CandidateDetails.of(
            "ana@example.test", "+502 5555 0000", "GT", null, null, false, null, null, null, null),
        NOW);
  }

  private final GenerateMyCvService generate =
      new GenerateMyCvService(
          id -> candidate,
          id -> hasProfessional ? Optional.of(professional()) : Optional.empty(),
          (ProfileCollectionsReadPort) profile -> ProfileCollections.empty(),
          id -> hasCandidate ? Optional.of(candidateProfile()) : Optional.empty(),
          profile ->
              new CandidateCollections(
                  List.of(new CandidateSkill("Java", 3)),
                  List.of(new CandidateLanguage("es", LanguageProficiency.NATIVE)),
                  List.of("GT")),
          (document, brand) -> {
            rendered.add(document);
            brands.add(brand);
            return new byte[] {'%', 'P', 'D', 'F'};
          },
          flags,
          (useCase, outcome) -> metrics.add(useCase + ":" + outcome));

  @Test
  void theCvCarriesTheOwnersProfileAndContactButNeverJobSearchData() {
    GeneratedCv cv = generate.execute(account);

    assertThat(cv.fileName()).isEqualTo("CV Ana Pérez.pdf");
    assertThat(cv.content()).isEqualTo(new byte[] {'%', 'P', 'D', 'F'});
    CvDocument shown = rendered.getFirst();
    assertThat(shown.fullName()).isEqualTo("Ana Pérez");
    assertThat(shown.contactEmail()).isEqualTo("ana@example.test");
    assertThat(shown.contactPhone()).isEqualTo("+502 5555 0000");
    assertThat(shown.skills()).containsExactly("Java");
    assertThat(shown.languages()).containsExactly("español (nativo)");
    // Nada de salario, disponibilidad, reubicación ni autorizaciones de trabajo en el documento.
    assertThat(shown.toString()).doesNotContain("GT", "salary", "relocation");
    assertThat(brands.getFirst().displayName()).isNull();
    assertThat(metrics).containsExactly("generate_my_cv:generated");
  }

  @Test
  void withoutACandidateProfileTheCvStillGeneratesWithoutContactOrSkills() {
    hasCandidate = false;

    generate.execute(account);

    CvDocument shown = rendered.getFirst();
    assertThat(shown.contactEmail()).isNull();
    assertThat(shown.skills()).isEmpty();
  }

  @Test
  void itIsRefusedWithoutTheCapabilityTheFlagOrAProfile() {
    candidate = false;
    assertThatThrownBy(() -> generate.execute(account))
        .isInstanceOf(ForbiddenCapabilityException.class);
    candidate = true;
    flagOn = false;
    assertThatThrownBy(() -> generate.execute(account)).isInstanceOf(NotFoundException.class);
    flagOn = true;
    hasProfessional = false;
    assertThatThrownBy(() -> generate.execute(account)).isInstanceOf(NotFoundException.class);

    assertThat(rendered).isEmpty();
    assertThat(metrics)
        .containsExactly(
            "generate_my_cv:forbidden", "generate_my_cv:disabled", "generate_my_cv:no_profile");
  }

  @Test
  void savingHandsTheGeneratedPdfToTheUploadWithItsName() {
    var save =
        new SaveGeneratedCvService(
            generate,
            command -> {
              uploads.add(command);
              return new CvFileView(UUID.randomUUID(), "CV Ana Pérez.pdf", "PDF", 4, NOW, true);
            });

    CvFileView saved = save.execute(account);

    assertThat(saved.current()).isTrue();
    assertThat(uploads)
        .containsExactly(
            new UploadCvCommand(account, "CV Ana Pérez.pdf", new byte[] {'%', 'P', 'D', 'F'}));
  }

  @Test
  void aGeneratedCvNeverPrintsItsContent() {
    GeneratedCv cv = generate.execute(account);

    assertThat(cv.toString()).doesNotContain("PDF", "Ana");
    assertThat(cv)
        .isEqualTo(generate.execute(account))
        .hasSameHashCodeAs(generate.execute(account));
    assertThat(cv.content()).isNotSameAs(cv.content());
  }
}
