package com.usac.jobseeker.auth.application.usecase.verification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.auth.application.support.RecruiterEmailTokenPort;
import com.usac.jobseeker.auth.application.usecase.confirmrecruiteremailverification.ConfirmRecruiterEmailVerificationCommand;
import com.usac.jobseeker.auth.application.usecase.confirmrecruiteremailverification.ConfirmRecruiterEmailVerificationService;
import com.usac.jobseeker.auth.application.usecase.requestrecruiteremailverification.RequestRecruiterEmailVerificationCommand;
import com.usac.jobseeker.auth.application.usecase.requestrecruiteremailverification.RequestRecruiterEmailVerificationService;
import com.usac.jobseeker.common.application.mail.EmailMessage;
import com.usac.jobseeker.common.application.mail.EmailSenderPort;
import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.UpstreamUnavailableException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.model.RecruiterBadge;
import com.usac.jobseeker.common.domain.model.RecruiterVerification;
import com.usac.jobseeker.common.domain.model.VerificationMethod;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** ADR-0029 enmienda 1: pedir y confirmar la verificación por correo corporativo. */
class EmailVerificationFlowTest {

  private final VerificationWorld world = new VerificationWorld();
  private boolean mailAvailable = true;
  private AccountId ana;
  private UUID acme;

  private final RecruiterEmailTokenPort tokens =
      new RecruiterEmailTokenPort() {
        @Override
        public String issue(UUID challengeId, AccountId account) {
          return challengeId + "|" + account.value();
        }

        @Override
        public Optional<Subject> verify(String token) {
          if (token == null || !token.contains("|")) {
            return Optional.empty();
          }
          String[] parts = token.split("\\|");
          return Optional.of(
              new Subject(UUID.fromString(parts[0]), new AccountId(UUID.fromString(parts[1]))));
        }
      };

  private final EmailSenderPort sender =
      new EmailSenderPort() {
        @Override
        public boolean isAvailable() {
          return mailAvailable;
        }

        @Override
        public void send(EmailMessage message) {
          // El envío real es de otro caso de uso.
        }
      };

  private RequestRecruiterEmailVerificationService request;
  private ConfirmRecruiterEmailVerificationService confirm;

  @BeforeEach
  void setUp() {
    acme = world.company("acme.com");
    ana = world.recruiter(RecruiterVerification.UNVERIFIED);
    world.join(ana, acme);
    request =
        new RequestRecruiterEmailVerificationService(
            world.flags,
            world.read,
            world.companies,
            world.domainStore,
            world.challengeStore,
            world.events::add,
            sender,
            (useCase, outcome) -> world.metrics.add(outcome),
            new RequestRecruiterEmailVerificationService.Settings(
                world.clock, Duration.ofHours(24), 2),
            UUID::randomUUID);
    confirm =
        new ConfirmRecruiterEmailVerificationService(
            world.flags,
            tokens,
            world.challengeStore,
            world.companies,
            world.read,
            world.change,
            world.audits::add,
            (useCase, outcome) -> world.metrics.add(outcome),
            world.clock);
  }

  private String codeOf(Runnable action) {
    return org.junit.jupiter.api.Assertions.assertThrows(
            ValidationFailedException.class, action::run)
        .violations()
        .stream()
        .map(FieldViolation::code)
        .findFirst()
        .orElseThrow();
  }

  private String requestFor(String address) {
    var result = request.execute(new RequestRecruiterEmailVerificationCommand(ana, address));
    return tokens.issue(result.challengeId(), ana);
  }

  @Test
  void anApprovedDomainAddressVerifiesTheAccountAsACompanyByEmail() {
    String token = requestFor("ana@Acme.com");

    assertThat(world.events)
        .singleElement()
        .satisfies(e -> assertThat(e.payload()).doesNotContain("ana@"));
    assertThat(confirm.execute(new ConfirmRecruiterEmailVerificationCommand(ana, token))).isTrue();

    assertThat(world.states).containsEntry(ana, RecruiterVerification.VERIFIED);
    var basis = world.bases.bases.get(ana);
    assertThat(basis.method()).isEqualTo(VerificationMethod.CORPORATE_EMAIL);
    assertThat(basis.kind().badge()).isEqualTo(RecruiterBadge.COMPANY);
    assertThat(basis.companyId()).isEqualTo(acme);
    assertThat(world.audits)
        .singleElement()
        .satisfies(a -> assertThat(a.action()).isEqualTo("RECRUITER_VERIFIED_BY_EMAIL"));
  }

  @Test
  void aTokenWorksOnlyOnce() {
    String token = requestFor("ana@acme.com");
    confirm.execute(new ConfirmRecruiterEmailVerificationCommand(ana, token));

    var again = new ConfirmRecruiterEmailVerificationCommand(ana, token);
    assertThatThrownBy(() -> confirm.execute(again)).isInstanceOf(NotFoundException.class);
  }

  @Test
  void aNewRequestInvalidatesThePreviousOne() {
    String first = requestFor("ana@acme.com");
    requestFor("ana2@acme.com");

    var old = new ConfirmRecruiterEmailVerificationCommand(ana, first);
    assertThatThrownBy(() -> confirm.execute(old)).isInstanceOf(NotFoundException.class);
  }

  @Test
  void anotherAccountWithTheLinkCannotConfirm() {
    String token = requestFor("ana@acme.com");
    AccountId luis = world.recruiter(RecruiterVerification.UNVERIFIED);
    world.join(luis, acme);

    var stolen = new ConfirmRecruiterEmailVerificationCommand(luis, token);
    assertThatThrownBy(() -> confirm.execute(stolen)).isInstanceOf(NotFoundException.class);
    assertThat(world.states).containsEntry(luis, RecruiterVerification.UNVERIFIED);
  }

  @Test
  void anExpiredOrGarbageTokenIsTheSameNotFound() {
    String token = requestFor("ana@acme.com");
    world.challengeStore.expireDue(VerificationWorld.NOW.plus(Duration.ofDays(2)), 10);

    var expired = new ConfirmRecruiterEmailVerificationCommand(ana, token);
    var garbage = new ConfirmRecruiterEmailVerificationCommand(ana, "basura");
    assertThatThrownBy(() -> confirm.execute(expired)).isInstanceOf(NotFoundException.class);
    assertThatThrownBy(() -> confirm.execute(garbage)).isInstanceOf(NotFoundException.class);
  }

  @Test
  void leavingTheCompanyBeforeConfirmingMakesTheLinkUseless() {
    String token = requestFor("ana@acme.com");
    world.companies.end(ana, VerificationWorld.NOW);

    var late = new ConfirmRecruiterEmailVerificationCommand(ana, token);
    assertThatThrownBy(() -> confirm.execute(late)).isInstanceOf(NotFoundException.class);
  }

  @Test
  void aSuspendedAccountDoesNotLeaveSuspensionThisWay() {
    String token = requestFor("ana@acme.com");
    world.states.put(ana, RecruiterVerification.SUSPENDED);

    var suspended = new ConfirmRecruiterEmailVerificationCommand(ana, token);
    assertThatThrownBy(() -> confirm.execute(suspended)).isInstanceOf(NotFoundException.class);
    assertThat(world.states).containsEntry(ana, RecruiterVerification.SUSPENDED);
  }

  @Test
  void eachRefusalOfTheRequestHasItsCode() {
    assertThat(codeOf(() -> requestFor("ana@gmail.com"))).isEqualTo("WRONG_DOMAIN");
    assertThat(codeOf(() -> requestFor("sin-arroba"))).isEqualTo("INVALID");
    assertThat(codeOf(() -> requestFor("a b@acme.com"))).isEqualTo("INVALID");
    assertThat(codeOf(() -> requestFor(null))).isEqualTo("INVALID");

    AccountId lone = world.recruiter(RecruiterVerification.UNVERIFIED);
    assertThat(
            codeOf(
                () ->
                    request.execute(
                        new RequestRecruiterEmailVerificationCommand(lone, "a@acme.com"))))
        .isEqualTo("NO_COMPANY");

    UUID empty = world.company();
    AccountId bare = world.recruiter(RecruiterVerification.UNVERIFIED);
    world.join(bare, empty);
    assertThat(
            codeOf(
                () ->
                    request.execute(
                        new RequestRecruiterEmailVerificationCommand(bare, "a@acme.com"))))
        .isEqualTo("NO_DOMAINS");

    AccountId done = world.recruiter(RecruiterVerification.VERIFIED);
    assertThat(
            codeOf(
                () ->
                    request.execute(
                        new RequestRecruiterEmailVerificationCommand(done, "a@acme.com"))))
        .isEqualTo("ALREADY_VERIFIED");
  }

  @Test
  void theDailyLimitStopsTheThirdRequest() {
    requestFor("a@acme.com");
    requestFor("b@acme.com");

    assertThat(codeOf(() -> requestFor("c@acme.com"))).isEqualTo("TOO_MANY");
  }

  @Test
  void withoutAMailProviderTheRequestFailsWithoutStoringAnything() {
    mailAvailable = false;

    assertThatThrownBy(() -> requestFor("ana@acme.com"))
        .isInstanceOf(UpstreamUnavailableException.class);
    assertThat(world.challenges).isEmpty();
  }

  @Test
  void theFlagOffAndNonRecruitersAreNotFoundOrForbidden() {
    world.flagOn = false;
    assertThatThrownBy(() -> requestFor("ana@acme.com")).isInstanceOf(NotFoundException.class);
    var off = new ConfirmRecruiterEmailVerificationCommand(ana, "x|y");
    assertThatThrownBy(() -> confirm.execute(off)).isInstanceOf(NotFoundException.class);

    world.flagOn = true;
    var stranger = new AccountId(UUID.randomUUID());
    var command = new RequestRecruiterEmailVerificationCommand(stranger, "a@acme.com");
    assertThatThrownBy(() -> request.execute(command))
        .isInstanceOf(com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException.class);
  }
}
