package com.usac.jobseeker.job.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.application.features.FeatureFlags;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.model.RecruiterBadge;
import com.usac.jobseeker.job.application.support.JobPostingView;
import com.usac.jobseeker.job.application.support.RecruiterCardPort;
import com.usac.jobseeker.job.application.usecase.getjobposting.GetJobPostingQuery;
import com.usac.jobseeker.job.application.usecase.getrecruiterprofile.GetRecruiterProfileService;
import com.usac.jobseeker.job.domain.model.JobStatus;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * BR-ACCT-08: el perfil de un reclutador es público solo con una vacante publicada y la bandera.
 */
class GetRecruiterProfileTest {

  private final JobFixture f = new JobFixture();
  private final UUID publicId = UUID.randomUUID();
  private final AccountId viewer = new AccountId(UUID.randomUUID());
  private boolean flagOn = true;
  private final java.util.Map<AccountId, RecruiterBadge> badges = new java.util.HashMap<>();
  private JobPostingView visible;
  private RecruiterCardPort.Card card;
  private RecruiterCardPort.Photo photo;

  private final FeatureFlagsPort flags =
      new FeatureFlagsPort() {
        @Override
        public boolean isEnabled(String flag) {
          return flagOn;
        }

        @Override
        public boolean isEnabledFor(String flag, AccountId account) {
          return flagOn && FeatureFlags.RECRUITER_PUBLIC_PROFILE.equals(flag);
        }
      };

  private final RecruiterCardPort cards =
      new RecruiterCardPort() {
        @Override
        public Optional<Card> byAccount(AccountId account) {
          return Optional.ofNullable(card).filter(c -> c.account().equals(account));
        }

        @Override
        public Optional<Card> byPublicId(UUID id) {
          return Optional.ofNullable(card).filter(c -> c.publicId().equals(id));
        }

        @Override
        public Optional<Photo> photoOf(AccountId account) {
          return Optional.ofNullable(photo);
        }
      };

  private final GetRecruiterProfileService service =
      new GetRecruiterProfileService(
          query -> {
            if (visible == null) {
              throw new NotFoundException();
            }
            return visible;
          },
          f.store,
          cards,
          account -> badges.getOrDefault(account, RecruiterBadge.NONE),
          flags);

  private void aPublishedPostingByTheRecruiter() {
    visible = JobStates.published(f);
    card =
        new RecruiterCardPort.Card(
            publicId,
            f.owner,
            "Ana Pérez",
            "Reclutadora técnica",
            "Biografía",
            "Acme",
            List.of("Tech"),
            List.of(
                new RecruiterCardPort.Experience(
                    "Acme", "Reclutadora", LocalDate.of(2020, 1, 1), null, "Búsqueda")),
            List.of(new RecruiterCardPort.Education("USAC", "Ingeniería", "BACHELOR", null)),
            true);
  }

  @Test
  void theCardOfAPublishedPostingCarriesThePublicDataAndNeverTheAccount() {
    aPublishedPostingByTheRecruiter();
    badges.put(f.owner, RecruiterBadge.COMPANY);

    var shown = service.ofPosting(viewer, visible.posting().id());

    assertThat(shown.publicId()).isEqualTo(publicId);
    assertThat(shown.fullName()).isEqualTo("Ana Pérez");
    assertThat(shown.company()).isEqualTo("Acme");
    assertThat(shown.badge()).isEqualTo(RecruiterBadge.COMPANY);
    assertThat(shown.toString()).doesNotContain(f.owner.value().toString());
  }

  @Test
  void anUnverifiedRecruiterHasNoBadgeAndAnIndependentOneHasItsOwn() {
    aPublishedPostingByTheRecruiter();
    assertThat(service.ofPosting(viewer, visible.posting().id()).badge())
        .isEqualTo(RecruiterBadge.NONE);

    badges.put(f.owner, RecruiterBadge.INDEPENDENT);

    assertThat(service.ofPosting(viewer, visible.posting().id()).badge())
        .isEqualTo(RecruiterBadge.INDEPENDENT);
    assertThat(service.byPublicId(viewer, publicId).badge()).isEqualTo(RecruiterBadge.INDEPENDENT);
  }

  @Test
  void withTheFlagOffEverythingIsNotFound() {
    aPublishedPostingByTheRecruiter();
    flagOn = false;

    var input4 = visible.posting().id();
    assertThatThrownBy(() -> service.ofPosting(viewer, input4))
        .isInstanceOf(NotFoundException.class);
    assertThatThrownBy(() -> service.byPublicId(viewer, publicId))
        .isInstanceOf(NotFoundException.class);
    assertThatThrownBy(() -> service.photo(viewer, publicId)).isInstanceOf(NotFoundException.class);
  }

  // La vacante que la persona no puede ver (o no existe) no revela quién la publicó.
  @Test
  void aPostingTheViewerCannotSeeShowsNoCard() {
    aPublishedPostingByTheRecruiter();
    var id = visible.posting().id();
    visible = null;

    assertThatThrownBy(() -> service.ofPosting(viewer, id)).isInstanceOf(NotFoundException.class);
  }

  @Test
  void aClosedPostingShowsNoCard() {
    aPublishedPostingByTheRecruiter();
    visible = JobStates.transition(f, visible, JobStatus.CLOSED);

    var input3 = visible.posting().id();
    assertThatThrownBy(() -> service.ofPosting(viewer, input3))
        .isInstanceOf(NotFoundException.class);
  }

  @Test
  void aRecruiterWithoutACardShowsNone() {
    aPublishedPostingByTheRecruiter();
    card = null;

    var input2 = visible.posting().id();
    assertThatThrownBy(() -> service.ofPosting(viewer, input2))
        .isInstanceOf(NotFoundException.class);
  }

  // BR-ACCT-08: sin una vacante publicada, el perfil no existe para los demás.
  @Test
  void theProfileByPublicIdNeedsAtLeastOnePublishedPosting() {
    aPublishedPostingByTheRecruiter();
    assertThat(service.byPublicId(viewer, publicId).fullName()).isEqualTo("Ana Pérez");

    visible = JobStates.transition(f, visible, JobStatus.CLOSED);

    assertThatThrownBy(() -> service.byPublicId(viewer, publicId))
        .isInstanceOf(NotFoundException.class);
    var input1 = UUID.randomUUID();
    assertThatThrownBy(() -> service.byPublicId(viewer, input1))
        .isInstanceOf(NotFoundException.class);
  }

  @Test
  void thePhotoFollowsTheSameConditionsAndIsNotFoundWithoutOne() {
    aPublishedPostingByTheRecruiter();

    assertThatThrownBy(() -> service.photo(viewer, publicId)).isInstanceOf(NotFoundException.class);
    photo = new RecruiterCardPort.Photo(new byte[] {1, 2}, "image/png");

    assertThat(service.photo(viewer, publicId).mediaType()).isEqualTo("image/png");
    visible = JobStates.transition(f, visible, JobStatus.CLOSED);
    assertThatThrownBy(() -> service.photo(viewer, publicId)).isInstanceOf(NotFoundException.class);
    assertThat(new GetJobPostingQuery(viewer, f.draft().posting().id())).isNotNull();
  }
}
