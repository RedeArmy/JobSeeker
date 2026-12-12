package com.usac.jobseeker.cv.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.auth.application.usecase.endorserecruiter.EndorseRecruiterCommand;
import com.usac.jobseeker.auth.application.usecase.getrecruiterverificationstatus.RecruiterVerificationStatus;
import com.usac.jobseeker.auth.application.usecase.requestrecruiteremailverification.RequestRecruiterEmailVerificationUseCase;
import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.UpstreamUnavailableException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.model.RecruiterBadge;
import com.usac.jobseeker.common.domain.model.RecruiterVerification;
import com.usac.jobseeker.common.domain.model.VerificationMethod;
import com.usac.jobseeker.cv.application.usecase.getapplicantprofiles.ApplicantProfile;
import java.security.Principal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.ui.ExtendedModelMap;

/** «Mi verificación»: el estado, el correo y los avales, con errores como códigos fijos. */
class RecruiterVerificationScreenControllerTest {

  private final UUID caller = UUID.randomUUID();
  private final UUID known = UUID.randomUUID();
  private final UUID unknown = UUID.randomUUID();
  private final Principal principal = caller::toString;
  private final List<EndorseRecruiterCommand> endorsed = new ArrayList<>();
  private RuntimeException requestFailure;
  private RuntimeException endorseFailure;
  private RecruiterVerificationStatus shown;

  private RecruiterVerificationStatus status(
      RecruiterVerification state, RecruiterBadge badge, VerificationMethod method, boolean can) {
    return new RecruiterVerificationStatus(
        state,
        badge,
        method,
        false,
        true,
        List.of("acme.com"),
        can,
        1,
        5,
        List.of(new AccountId(known), new AccountId(unknown)));
  }

  private final RecruiterVerificationScreenController screen =
      new RecruiterVerificationScreenController(
          account -> shown,
          command -> {
            if (requestFailure != null) {
              throw requestFailure;
            }
            return new RequestRecruiterEmailVerificationUseCase.Result(
                UUID.randomUUID(), Instant.EPOCH);
          },
          command -> {
            if (endorseFailure != null) {
              throw endorseFailure;
            }
            endorsed.add(command);
          },
          query ->
              List.of(
                  new ApplicantProfile(
                      known, "Luis Pérez", "Analista", "luis@x.test", null, false)));

  private static ValidationFailedException refused(String code) {
    return new ValidationFailedException(List.of(new FieldViolation("x", code)));
  }

  @Test
  void aVerifiedRecruiterSeesItsBadgeAndTheColleaguesItCanEndorseByName() {
    shown =
        status(
            RecruiterVerification.VERIFIED,
            RecruiterBadge.COMPANY,
            VerificationMethod.CORPORATE_EMAIL,
            true);
    var model = new ExtendedModelMap();

    assertThat(screen.page(principal, null, null, model)).isEqualTo("cv/recruiter-verification");

    assertThat(model)
        .containsEntry("state", "VERIFIED")
        .containsEntry("badge", "Empresa verificada")
        .containsEntry("hasBadge", true)
        .containsEntry("method", "por correo corporativo")
        .containsEntry("canEndorse", true)
        .containsEntry("given", 1L)
        .containsEntry("max", 5)
        .containsEntry("sent", false)
        .containsEntry("error", null);
    @SuppressWarnings("unchecked")
    var colleagues =
        (List<RecruiterVerificationScreenController.Colleague>) model.get("colleagues");
    assertThat(colleagues).extracting("name").containsExactly("Luis Pérez", "Sin nombre");
    assertThat(model.toString()).doesNotContain("luis@x.test");
  }

  @Test
  void anUnverifiedRecruiterSeesNoBadgeAndNoColleagues() {
    shown =
        new RecruiterVerificationStatus(
            RecruiterVerification.UNVERIFIED,
            RecruiterBadge.NONE,
            null,
            false,
            true,
            List.of("acme.com"),
            false,
            0,
            5,
            List.of());
    var model = new ExtendedModelMap();

    screen.page(principal, "WRONG_DOMAIN", "1", model);

    assertThat(model)
        .containsEntry("hasBadge", false)
        .containsEntry("method", null)
        .containsEntry("sent", true)
        .containsEntry("error", "Esa dirección no es de un dominio aprobado para tu empresa.");
    assertThat((List<?>) model.get("colleagues")).isEmpty();
  }

  @Test
  void anUnknownErrorCodeShowsNothingBecauseNothingFromTheUrlIsReflected() {
    shown =
        status(
            RecruiterVerification.VERIFIED,
            RecruiterBadge.INDEPENDENT,
            VerificationMethod.INDEPENDENT_OPERATOR,
            false);
    var model = new ExtendedModelMap();

    screen.page(principal, "<script>", null, model);

    assertThat(model).containsEntry("error", null);
  }

  @Test
  void requestingTheEmailRedirectsWithItsOutcome() {
    assertThat(screen.requestEmail(principal, "a@acme.com"))
        .isEqualTo("redirect:/app/recruiter-verification?sent=1");

    requestFailure = refused("TOO_MANY");
    assertThat(screen.requestEmail(principal, "a@acme.com"))
        .isEqualTo("redirect:/app/recruiter-verification?error=TOO_MANY");
    requestFailure = new UpstreamUnavailableException("mail", null);
    assertThat(screen.requestEmail(principal, "a@acme.com"))
        .isEqualTo("redirect:/app/recruiter-verification?error=unavailable");
  }

  @Test
  void endorsingRedirectsAndEachRefusalHasItsCode() {
    assertThat(screen.endorse(principal, known.toString()))
        .isEqualTo("redirect:/app/recruiter-verification");
    assertThat(endorsed).singleElement().satisfies(c -> assertThat(c.revoke()).isFalse());

    endorseFailure = refused("LIMIT_REACHED");
    assertThat(screen.endorse(principal, known.toString()))
        .isEqualTo("redirect:/app/recruiter-verification?error=LIMIT_REACHED");
    assertThatThrownBy(() -> screen.endorse(principal, "no-es-uuid"))
        .isInstanceOf(NotFoundException.class);
  }

  @Test
  void anAccountThatIsNotAColleagueOrABadIdLeadsBackWithTheGoneError() {
    endorseFailure = new NotFoundException();
    var colleague = known.toString();
    assertThatThrownBy(() -> screen.endorse(principal, colleague))
        .isInstanceOf(NotFoundException.class);
    assertThat(screen.gone()).isEqualTo("redirect:/app/recruiter-verification?error=gone");
  }
}
