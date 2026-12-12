package com.usac.jobseeker.auth.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.auth.application.usecase.confirmrecruiteremailverification.ConfirmRecruiterEmailVerificationCommand;
import com.usac.jobseeker.auth.application.usecase.endorserecruiter.EndorseRecruiterCommand;
import com.usac.jobseeker.auth.application.usecase.getrecruiterverificationstatus.RecruiterVerificationStatus;
import com.usac.jobseeker.auth.application.usecase.managecompanyemaildomains.ManageCompanyEmailDomainsCommand;
import com.usac.jobseeker.auth.application.usecase.requestrecruiteremailverification.RequestRecruiterEmailVerificationCommand;
import com.usac.jobseeker.auth.application.usecase.requestrecruiteremailverification.RequestRecruiterEmailVerificationUseCase;
import com.usac.jobseeker.auth.application.usecase.verifyindependentrecruiter.VerifyIndependentRecruiterCommand;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.model.RecruiterBadge;
import com.usac.jobseeker.common.domain.model.RecruiterVerification;
import com.usac.jobseeker.common.domain.model.VerificationMethod;
import java.security.Principal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.ui.ExtendedModelMap;

/**
 * Los controladores de la verificación del reclutador: solo traducen, la regla es del caso de uso.
 */
class RecruiterVerificationWebTest {

  private final UUID caller = UUID.randomUUID();
  private final Principal principal = caller::toString;
  private final List<Object> commands = new ArrayList<>();
  private boolean verified = true;

  private final RecruiterVerificationController api =
      new RecruiterVerificationController(
          account ->
              new RecruiterVerificationStatus(
                  RecruiterVerification.VERIFIED,
                  RecruiterBadge.COMPANY,
                  VerificationMethod.ENDORSEMENT,
                  true,
                  true,
                  List.of("acme.com"),
                  false,
                  2,
                  5,
                  List.of(new AccountId(caller))),
          command -> {
            commands.add(command);
            return new RequestRecruiterEmailVerificationUseCase.Result(
                UUID.randomUUID(), Instant.parse("2026-12-12T10:00:00Z"));
          },
          command -> {
            commands.add(command);
            return verified;
          },
          commands::add);

  @Test
  void theStatusIsTranslatedWithoutLosingAnyField() {
    var status = api.mine(principal);

    assertThat(status.state()).isEqualTo("VERIFIED");
    assertThat(status.badge()).isEqualTo("COMPANY");
    assertThat(status.method()).isEqualTo("ENDORSEMENT");
    assertThat(status.needsReview()).isTrue();
    assertThat(status.emailDomains()).containsExactly("acme.com");
    assertThat(status.endorsementsGiven()).isEqualTo(2);
    assertThat(status.maxEndorsements()).isEqualTo(5);
    assertThat(status.unverifiedColleagues()).containsExactly(caller);
  }

  @Test
  void aStatusWithoutMethodHasNoMethodName() {
    var controller =
        new RecruiterVerificationController(
            account ->
                new RecruiterVerificationStatus(
                    RecruiterVerification.UNVERIFIED,
                    RecruiterBadge.NONE,
                    null,
                    false,
                    false,
                    List.of(),
                    false,
                    0,
                    5,
                    List.of()),
            c -> null,
            c -> false,
            c -> {});

    assertThat(controller.mine(principal).method()).isNull();
  }

  @Test
  void requestingAndConfirmingPassTheCallerAndTheBody() {
    var requested =
        api.requestEmail(principal, new RecruiterVerificationController.EmailRequest("a@acme.com"));
    var confirmed =
        api.confirmEmail(principal, new RecruiterVerificationController.ConfirmRequest("tok.en.x"));

    assertThat(requested.expiresAt()).isEqualTo(Instant.parse("2026-12-12T10:00:00Z"));
    assertThat(confirmed.verified()).isTrue();
    assertThat(commands.get(0))
        .isEqualTo(
            new RequestRecruiterEmailVerificationCommand(new AccountId(caller), "a@acme.com"));
    assertThat(((ConfirmRecruiterEmailVerificationCommand) commands.get(1)).account().value())
        .isEqualTo(caller);
  }

  @Test
  void aMissingBodyReachesTheUseCaseAsMissingData() {
    api.requestEmail(principal, null);
    api.confirmEmail(principal, null);

    assertThat(((RequestRecruiterEmailVerificationCommand) commands.get(0)).address()).isNull();
    assertThat(((ConfirmRecruiterEmailVerificationCommand) commands.get(1)).token()).isNull();
  }

  @Test
  void endorsingAndRevokingPassTheRevokeFlagAndRefuseABadId() {
    UUID colleague = UUID.randomUUID();
    api.endorse(
        principal, new RecruiterVerificationController.EndorsementRequest(colleague.toString()));
    api.revoke(principal, colleague.toString());

    assertThat(((EndorseRecruiterCommand) commands.get(0)).revoke()).isFalse();
    assertThat(((EndorseRecruiterCommand) commands.get(1)).revoke()).isTrue();
    assertThat(((EndorseRecruiterCommand) commands.get(1)).endorsed().value()).isEqualTo(colleague);
    assertThatThrownBy(() -> api.revoke(principal, "no-es-uuid"))
        .isInstanceOf(NotFoundException.class);
  }

  @Test
  void theOperatorEndpointsManageDomainsAndIndependents() {
    var admin =
        new CompanyEmailDomainController(
            command -> {
              commands.add(command);
              return List.of("acme.com");
            },
            command -> {
              commands.add(command);
              return true;
            });
    UUID company = UUID.randomUUID();
    UUID target = UUID.randomUUID();

    assertThat(admin.add(principal, company.toString(), "acme.com")).containsExactly("acme.com");
    assertThat(admin.remove(principal, company.toString(), "acme.com")).containsExactly("acme.com");
    assertThat(admin.independent(principal, target.toString()).changed()).isTrue();

    assertThat(((ManageCompanyEmailDomainsCommand) commands.get(0)).add()).isTrue();
    assertThat(((ManageCompanyEmailDomainsCommand) commands.get(1)).add()).isFalse();
    assertThat(((VerifyIndependentRecruiterCommand) commands.get(2)).target().value())
        .isEqualTo(target);
    assertThatThrownBy(() -> admin.add(principal, "x", "acme.com"))
        .isInstanceOf(NotFoundException.class);
  }

  @Test
  void theConfirmationScreenOnlyShowsAButtonUntilItIsPosted() {
    var screen = new RecruiterEmailConfirmScreenController(command -> verified);
    var model = new ExtendedModelMap();

    assertThat(screen.page("tok", model)).isEqualTo("auth/recruiter-email-confirm");
    assertThat(model).containsEntry("token", "tok");
    assertThat(screen.page(null, model)).isEqualTo("auth/recruiter-email-confirm");
    assertThat(model).containsEntry("token", "");

    assertThat(screen.confirm(principal, "tok", model)).isEqualTo("auth/recruiter-email-confirmed");
    assertThat(model).containsEntry("verified", true);
    assertThat(screen.invalid()).isEqualTo("auth/recruiter-email-invalid");
  }
}
