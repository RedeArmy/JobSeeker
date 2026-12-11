package com.usac.jobseeker.cv.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.StaleStateException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.support.Stamp;
import com.usac.jobseeker.cv.application.usecase.getmyprofessionalprofile.ProfessionalProfileReadPort;
import com.usac.jobseeker.cv.application.usecase.getmyprofessionalprofile.ProfileCollectionsReadPort;
import com.usac.jobseeker.cv.application.usecase.getmyprofilephoto.GetMyProfilePhotoQuery;
import com.usac.jobseeker.cv.application.usecase.getmyprofilephoto.GetMyProfilePhotoUseCase;
import com.usac.jobseeker.cv.application.usecase.getmyprofilephoto.ProfilePhotoContent;
import com.usac.jobseeker.cv.application.usecase.getmyprofilephoto.ProfilePhotoView;
import com.usac.jobseeker.cv.application.usecase.getmyrecruiterprofile.GetMyRecruiterProfileService;
import com.usac.jobseeker.cv.application.usecase.getrecruiterpresentation.GetRecruiterPresentationService;
import com.usac.jobseeker.cv.application.usecase.saverecruiterprofile.RecruiterProfileStorePort;
import com.usac.jobseeker.cv.application.usecase.saverecruiterprofile.SaveRecruiterProfileCommand;
import com.usac.jobseeker.cv.application.usecase.saverecruiterprofile.SaveRecruiterProfileService;
import com.usac.jobseeker.cv.domain.model.Certification;
import com.usac.jobseeker.cv.domain.model.Education;
import com.usac.jobseeker.cv.domain.model.EducationLevel;
import com.usac.jobseeker.cv.domain.model.Experience;
import com.usac.jobseeker.cv.domain.model.ProfessionalIdentity;
import com.usac.jobseeker.cv.domain.model.ProfessionalProfile;
import com.usac.jobseeker.cv.domain.model.ProfessionalProfileId;
import com.usac.jobseeker.cv.domain.model.ProfileCollections;
import com.usac.jobseeker.cv.domain.model.ProfileItemId;
import com.usac.jobseeker.cv.domain.model.RecruiterProfile;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** BR-ACCT-07 y 08 por los casos de uso reales, sobre dobles en memoria. */
class RecruiterProfileUseCasesTest {

  private final AccountId recruiter = new AccountId(UUID.randomUUID());
  private final Set<AccountId> recruiters = new HashSet<>(Set.of(recruiter));
  private final Map<AccountId, RecruiterProfile> stored = new HashMap<>();
  private final List<String> metrics = new ArrayList<>();
  private boolean loseTheRace;
  private boolean hasPhoto;
  private ProfessionalProfile professional;
  private ProfileCollections items = ProfileCollections.empty();

  private final RecruiterProfileStorePort store =
      new RecruiterProfileStorePort() {
        @Override
        public Optional<RecruiterProfile> findByAccount(AccountId account) {
          return Optional.ofNullable(stored.get(account));
        }

        @Override
        public boolean insert(RecruiterProfile profile) {
          return !loseTheRace && stored.putIfAbsent(profile.accountId(), profile) == null;
        }

        @Override
        public boolean updateIfVersion(RecruiterProfile profile, long expectedVersion) {
          RecruiterProfile current = stored.get(profile.accountId());
          if (loseTheRace || current == null || current.version() != expectedVersion) {
            return false;
          }
          stored.put(profile.accountId(), profile);
          return true;
        }
      };

  private final Stamp stamp =
      new Stamp(
          Clock.fixed(Instant.parse("2026-12-11T10:00:00Z"), ZoneOffset.UTC), UUID::randomUUID);
  private final SaveRecruiterProfileService save =
      new SaveRecruiterProfileService(
          store,
          recruiters::contains,
          (useCase, outcome) -> metrics.add(useCase + ":" + outcome),
          stamp);
  private final GetMyRecruiterProfileService mine =
      new GetMyRecruiterProfileService(store, recruiters::contains);

  private final GetMyProfilePhotoUseCase photos =
      new GetMyProfilePhotoUseCase() {
        @Override
        public Optional<ProfilePhotoView> describe(GetMyProfilePhotoQuery query) {
          return hasPhoto ? Optional.of(new ProfilePhotoView("PNG", "t")) : Optional.empty();
        }

        @Override
        public Optional<ProfilePhotoContent> read(GetMyProfilePhotoQuery query) {
          return Optional.empty();
        }
      };

  private final GetRecruiterPresentationService presentation =
      new GetRecruiterPresentationService(
          new ProfessionalProfileReadPort() {
            @Override
            public Optional<ProfessionalProfile> findByAccountId(AccountId account) {
              return Optional.ofNullable(professional).filter(p -> p.accountId().equals(account));
            }
          },
          id -> Optional.ofNullable(professional).filter(p -> p.id().equals(id)),
          new ProfileCollectionsReadPort() {
            @Override
            public ProfileCollections findByProfileId(ProfessionalProfileId id) {
              return items;
            }
          },
          store,
          recruiters::contains,
          photos);

  private SaveRecruiterProfileCommand command(String company, List<String> areas, long version) {
    return new SaveRecruiterProfileCommand(recruiter, company, areas, version);
  }

  private void withProfessional() {
    professional =
        ProfessionalProfile.create(
            new ProfessionalProfileId(UUID.randomUUID()),
            recruiter,
            ProfessionalIdentity.of("Ana Pérez", "Reclutadora técnica", "Biografía"),
            stamp.clock().instant());
  }

  @Test
  void anAccountWithoutTheCapabilityCannotReadOrSave() {
    AccountId nobody = new AccountId(UUID.randomUUID());

    assertThatThrownBy(() -> mine.execute(nobody)).isInstanceOf(ForbiddenCapabilityException.class);
    assertThatThrownBy(
            () -> save.execute(new SaveRecruiterProfileCommand(nobody, "Acme", List.of(), 0)))
        .isInstanceOf(ForbiddenCapabilityException.class);
    assertThat(stored).isEmpty();
  }

  @Test
  void beforeSavingTheProfileIsEmptyAtVersionZero() {
    var view = mine.execute(recruiter);

    assertThat(view.version()).isZero();
    assertThat(view.company()).isNull();
    assertThat(view.specializations()).isEmpty();
  }

  @Test
  void savingCreatesThenEditsWithOptimisticVersioning() {
    var created = save.execute(command("Acme", List.of("Tech"), 0));
    var edited = save.execute(command("Acme", List.of("Tech", "Finanzas"), 1));

    assertThat(created.version()).isEqualTo(1);
    assertThat(edited.version()).isEqualTo(2);
    assertThat(mine.execute(recruiter).specializations()).containsExactly("Tech", "Finanzas");
    assertThat(metrics)
        .containsExactly("save_recruiter_profile:created", "save_recruiter_profile:updated");
  }

  @Test
  void savingTheSameThingAgainDoesNotBumpTheVersion() {
    save.execute(command("Acme", List.of("Tech"), 0));

    var again = save.execute(command("Acme", List.of("Tech"), 1));

    assertThat(again.version()).isEqualTo(1);
    assertThat(metrics).last().isEqualTo("save_recruiter_profile:unchanged");
  }

  @Test
  void aStaleVersionIsRejectedInEveryWay() {
    assertThatThrownBy(() -> save.execute(command("Acme", List.of(), 3)))
        .isInstanceOf(StaleStateException.class);
    save.execute(command("Acme", List.of(), 0));

    assertThatThrownBy(() -> save.execute(command("Otra", List.of(), 0)))
        .isInstanceOf(StaleStateException.class);
    loseTheRace = true;
    assertThatThrownBy(() -> save.execute(command("Otra", List.of(), 1)))
        .isInstanceOf(StaleStateException.class);
  }

  @Test
  void aLostCreationRaceIsStale() {
    loseTheRace = true;

    assertThatThrownBy(() -> save.execute(command("Acme", List.of(), 0)))
        .isInstanceOf(StaleStateException.class);
  }

  @Test
  void invalidDataIsRejectedAndCounted() {
    assertThatThrownBy(() -> save.execute(command("x".repeat(500), List.of(), 0)))
        .isInstanceOf(ValidationFailedException.class);
    assertThat(metrics).containsExactly("save_recruiter_profile:invalid");
  }

  // BR-ACCT-08: lo que se muestra; sin certificaciones ni proyectos.
  @Test
  void thePresentationCarriesOnlyWhatIsPublic() {
    withProfessional();
    save.execute(command("Acme", List.of("Tech"), 0));
    hasPhoto = true;
    items =
        new ProfileCollections(
            List.of(
                new Experience(
                    new ProfileItemId(UUID.randomUUID()),
                    "Acme",
                    "Reclutadora",
                    LocalDate.of(2020, 1, 1),
                    null,
                    "Búsqueda técnica",
                    null)),
            List.of(
                new Education(
                    new ProfileItemId(UUID.randomUUID()),
                    "USAC",
                    "Ingeniería",
                    EducationLevel.BACHELOR,
                    LocalDate.of(2019, 12, 1))),
            List.<Certification>of(),
            List.of());

    var shown = presentation.byAccount(recruiter).orElseThrow();

    assertThat(shown.publicId()).isEqualTo(professional.id().value());
    assertThat(shown.account()).isEqualTo(recruiter);
    assertThat(shown.fullName()).isEqualTo("Ana Pérez");
    assertThat(shown.company()).isEqualTo("Acme");
    assertThat(shown.specializations()).containsExactly("Tech");
    assertThat(shown.experiences()).hasSize(1);
    assertThat(shown.education()).hasSize(1);
    assertThat(shown.hasPhoto()).isTrue();
    assertThat(presentation.byPublicId(professional.id().value())).contains(shown);
  }

  @Test
  void withoutARecruiterRowTheCompanyAndAreasAreEmpty() {
    withProfessional();

    var shown = presentation.byAccount(recruiter).orElseThrow();

    assertThat(shown.company()).isNull();
    assertThat(shown.specializations()).isEmpty();
    assertThat(shown.hasPhoto()).isFalse();
  }

  // BR-ACCT-04: un perfil de una cuenta sin la capacidad no es un perfil de reclutador.
  @Test
  void aProfileWithoutTheCapabilityOrWithoutAProfessionalOneIsAbsent() {
    assertThat(presentation.byAccount(recruiter)).isEmpty();
    withProfessional();
    recruiters.clear();

    assertThat(presentation.byAccount(recruiter)).isEmpty();
    assertThat(presentation.byPublicId(professional.id().value())).isEmpty();
    assertThat(presentation.byPublicId(UUID.randomUUID())).isEmpty();
  }
}
