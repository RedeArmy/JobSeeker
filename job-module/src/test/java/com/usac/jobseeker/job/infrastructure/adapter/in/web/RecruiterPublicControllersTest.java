package com.usac.jobseeker.job.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.job.application.support.RecruiterCardPort;
import com.usac.jobseeker.job.application.support.RecruiterProfileView;
import com.usac.jobseeker.job.application.usecase.getrecruiterprofile.GetRecruiterProfileUseCase;
import java.security.Principal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.ui.ConcurrentModel;
import org.springframework.ui.Model;

/** La traducción a la respuesta y la plantilla: la imagen sale con tipo fijo y sin adivinar. */
class RecruiterPublicControllersTest {

  private final UUID publicId = UUID.randomUUID();
  private final Principal principal = UUID.randomUUID()::toString;
  private final RecruiterProfileView shown =
      new RecruiterProfileView(
          publicId,
          "Ana Pérez",
          "Reclutadora",
          "Bio",
          "Acme",
          List.of("Tech"),
          List.of(
              new RecruiterCardPort.Experience(
                  "Acme", "Reclutadora", LocalDate.of(2020, 1, 1), null, "Búsqueda")),
          List.of(new RecruiterCardPort.Education("USAC", "Ingeniería", "BACHELOR", null)),
          true,
          com.usac.jobseeker.common.domain.model.RecruiterBadge.INDEPENDENT);

  private final GetRecruiterProfileUseCase profiles =
      new GetRecruiterProfileUseCase() {
        @Override
        public RecruiterProfileView ofPosting(
            com.usac.jobseeker.common.domain.model.AccountId viewer,
            com.usac.jobseeker.job.domain.model.JobPostingId posting) {
          return shown;
        }

        @Override
        public RecruiterProfileView byPublicId(
            com.usac.jobseeker.common.domain.model.AccountId viewer, UUID id) {
          return shown;
        }

        @Override
        public RecruiterCardPort.Photo photo(
            com.usac.jobseeker.common.domain.model.AccountId viewer, UUID id) {
          return new RecruiterCardPort.Photo(new byte[] {7, 8, 9}, "image/jpeg");
        }
      };

  private final RecruiterPublicController api = new RecruiterPublicController(profiles);
  private final RecruiterPublicScreenController screen =
      new RecruiterPublicScreenController(profiles);

  @Test
  void theApiMapsEveryFieldAndNeverCarriesTheAccount() {
    var profile = api.byPublicId(principal, publicId.toString());

    assertThat(profile.id()).isEqualTo(publicId);
    assertThat(profile.fullName()).isEqualTo("Ana Pérez");
    assertThat(profile.experience()).singleElement().extracting("title").isEqualTo("Reclutadora");
    assertThat(profile.education()).singleElement().extracting("institution").isEqualTo("USAC");
    assertThat(profile.badge()).isEqualTo("INDEPENDENT");
    assertThat(api.ofPosting(principal, UUID.randomUUID().toString()).company()).isEqualTo("Acme");
  }

  @Test
  void thePhotoHasAFixedTypeNoSniffingAndPrivateCache() {
    var response = api.photo(principal, publicId.toString());

    assertThat(response.getBody()).containsExactly(7, 8, 9);
    assertThat(response.getHeaders().getContentType()).hasToString("image/jpeg");
    assertThat(response.getHeaders().getFirst("X-Content-Type-Options")).isEqualTo("nosniff");
    assertThat(response.getHeaders().getFirst(HttpHeaders.CACHE_CONTROL)).contains("private");
    assertThat(screen.photo(principal, publicId.toString()).getBody()).containsExactly(7, 8, 9);
  }

  @Test
  void theScreenRendersTheCardAsAFragmentAndThePageWhole() {
    Model card = new ConcurrentModel();
    Model page = new ConcurrentModel();

    assertThat(screen.card(principal, UUID.randomUUID().toString(), card))
        .isEqualTo("job/recruiter :: card");
    assertThat(screen.page(principal, publicId.toString(), page)).isEqualTo("job/recruiter");
    assertThat(page.getAttribute("r")).isSameAs(shown);
  }

  @Test
  void anIdentifierThatIsNotAUuidIsNotFound() {
    assertThatThrownBy(() -> api.byPublicId(principal, "no-es-uuid"))
        .isInstanceOf(NotFoundException.class);
    assertThatThrownBy(() -> screen.photo(principal, "no-es-uuid"))
        .isInstanceOf(NotFoundException.class);
  }
}
