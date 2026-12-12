package com.usac.jobseeker.auth.application.usecase.verification;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.auth.application.support.RecruiterEmailComposer;
import com.usac.jobseeker.auth.application.support.RecruiterEmailTokenPort;
import com.usac.jobseeker.auth.application.support.RevokeCompanyVerificationOnDeparture;
import com.usac.jobseeker.auth.application.usecase.changerecruiterverification.ChangeRecruiterVerificationCommand;
import com.usac.jobseeker.auth.application.usecase.getrecruiterverificationstatus.GetRecruiterVerificationStatusService;
import com.usac.jobseeker.auth.application.usecase.sendrecruiteremailchallenge.SendRecruiterEmailChallengeService;
import com.usac.jobseeker.auth.application.usecase.sendrecruiteremailchallenge.SendRecruiterEmailChallengeUseCase.Result;
import com.usac.jobseeker.auth.domain.event.RecruiterEmailChallengeRequested;
import com.usac.jobseeker.auth.domain.model.RecruiterEmailChallenge;
import com.usac.jobseeker.auth.domain.model.VerificationBasis;
import com.usac.jobseeker.auth.domain.model.VerificationKind;
import com.usac.jobseeker.auth.infrastructure.adapter.in.event.SendRecruiterEmailChallengeConsumer;
import com.usac.jobseeker.auth.infrastructure.adapter.in.job.ExpireRecruiterEmailChallengesJob;
import com.usac.jobseeker.common.application.mail.EmailMessage;
import com.usac.jobseeker.common.application.mail.EmailSenderPort;
import com.usac.jobseeker.common.application.outbox.OutboxEvent;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.model.RecruiterBadge;
import com.usac.jobseeker.common.domain.model.RecruiterVerification;
import com.usac.jobseeker.common.domain.model.VerificationMethod;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Estado de la verificación, envío del correo, salida de la empresa y tareas de apoyo. */
class VerificationSupportServicesTest {

  private final VerificationWorld world = new VerificationWorld();
  private UUID acme;
  private AccountId ana;
  private AccountId luis;

  @BeforeEach
  void setUp() {
    acme = world.company("acme.com");
    ana = world.recruiter(RecruiterVerification.VERIFIED);
    luis = world.recruiter(RecruiterVerification.UNVERIFIED);
    world.join(ana, acme);
    world.join(luis, acme);
  }

  private GetRecruiterVerificationStatusService status() {
    return new GetRecruiterVerificationStatusService(
        world.flags,
        world.read,
        world.bases,
        world.companies,
        world.domainStore,
        world.endorsementStore,
        5);
  }

  @Test
  void aVerifiedRecruiterSeesItsBadgeColleaguesAndEndorsements() {
    world.endorsementStore.activate(
        ana, world.recruiter(RecruiterVerification.VERIFIED), VerificationWorld.NOW);

    var mine = status().execute(ana);

    assertThat(mine.state()).isEqualTo(RecruiterVerification.VERIFIED);
    assertThat(mine.badge()).isEqualTo(RecruiterBadge.COMPANY);
    assertThat(mine.method()).isEqualTo(VerificationMethod.OPERATOR);
    assertThat(mine.canEndorse()).isTrue();
    assertThat(mine.endorsementsGiven()).isEqualTo(1);
    assertThat(mine.maxEndorsements()).isEqualTo(5);
    assertThat(mine.emailDomains()).containsExactly("acme.com");
    assertThat(mine.unverifiedColleagues()).containsExactly(luis);
    assertThat(mine.inCompany()).isTrue();
  }

  @Test
  void anUnverifiedRecruiterSeesTheEmailRouteButCannotEndorse() {
    var mine = status().execute(luis);

    assertThat(mine.badge()).isEqualTo(RecruiterBadge.NONE);
    assertThat(mine.method()).isNull();
    assertThat(mine.canEndorse()).isFalse();
    assertThat(mine.emailDomains()).containsExactly("acme.com");
    assertThat(mine.unverifiedColleagues()).isEmpty();
  }

  @Test
  void anIndependentOrEndorsedBasisChangesBadgeAndEndorsingRights() {
    AccountId free = world.recruiter(RecruiterVerification.VERIFIED);
    world.bases.upsert(VerificationBasis.byOperator(free, ana, VerificationWorld.NOW));
    world.bases.upsert(
        new VerificationBasis(
            free,
            VerificationKind.INDEPENDENT,
            VerificationMethod.INDEPENDENT_OPERATOR,
            null,
            ana,
            null,
            false,
            VerificationWorld.NOW));
    var independent = status().execute(free);

    assertThat(independent.badge()).isEqualTo(RecruiterBadge.INDEPENDENT);
    assertThat(independent.inCompany()).isFalse();
    assertThat(independent.canEndorse()).isFalse();
    assertThat(independent.emailDomains()).isEmpty();

    world.bases.upsert(
        new VerificationBasis(
            ana,
            VerificationKind.COMPANY,
            VerificationMethod.ENDORSEMENT,
            acme,
            null,
            luis,
            true,
            VerificationWorld.NOW));
    var endorsed = status().execute(ana);
    assertThat(endorsed.canEndorse()).isFalse();
    assertThat(endorsed.needsReview()).isTrue();
  }

  @Test
  void withTheFlagOffOnlyStateAndBadgeAreShown() {
    world.flagOn = false;

    var mine = status().execute(ana);

    assertThat(mine.emailDomains()).isEmpty();
    assertThat(mine.canEndorse()).isFalse();
    assertThat(mine.unverifiedColleagues()).isEmpty();
    assertThat(mine.badge()).isEqualTo(RecruiterBadge.COMPANY);
  }

  // ---- envío del correo ----

  private final List<EmailMessage> sent = new ArrayList<>();
  private boolean mailAvailable = true;

  private final RecruiterEmailTokenPort tokens =
      new RecruiterEmailTokenPort() {
        @Override
        public String issue(UUID challengeId, AccountId account) {
          return "ficha";
        }

        @Override
        public java.util.Optional<Subject> verify(String token) {
          return java.util.Optional.empty();
        }
      };

  private SendRecruiterEmailChallengeService sender(String baseUrl) {
    return new SendRecruiterEmailChallengeService(
        world.challengeStore,
        tokens,
        new RecruiterEmailComposer(baseUrl, "/app/recruiter-verification/confirm"),
        new EmailSenderPort() {
          @Override
          public boolean isAvailable() {
            return mailAvailable;
          }

          @Override
          public void send(EmailMessage message) {
            sent.add(message);
          }
        },
        (useCase, outcome) -> world.metrics.add(outcome),
        world.clock);
  }

  private RecruiterEmailChallenge open() {
    var challenge =
        RecruiterEmailChallenge.open(
            UUID.randomUUID(),
            luis,
            acme,
            "luis@acme.com",
            VerificationWorld.NOW,
            VerificationWorld.NOW.plus(Duration.ofHours(24)));
    world.challengeStore.replacePending(challenge, VerificationWorld.NOW);
    return challenge;
  }

  @Test
  void theChallengeIsSentOnceAndItsAddressIsForgotten() {
    var challenge = open();

    assertThat(sender("https://jobseeker.example").execute(challenge.id())).isEqualTo(Result.SENT);

    assertThat(sent).singleElement().satisfies(m -> assertThat(m.to()).isEqualTo("luis@acme.com"));
    assertThat(world.challenges.get(challenge.id()).address()).isNull();
    assertThat(sender("https://jobseeker.example").execute(challenge.id()))
        .isEqualTo(Result.SKIPPED);
    assertThat(sent).hasSize(1);
  }

  @Test
  void anUnknownChallengeIsSkippedAndAMissingProviderOrUrlIsNotConfigured() {
    assertThat(sender("https://x").execute(UUID.randomUUID())).isEqualTo(Result.SKIPPED);

    var challenge = open();
    mailAvailable = false;
    assertThat(sender("https://x").execute(challenge.id())).isEqualTo(Result.NOT_CONFIGURED);
    mailAvailable = true;
    assertThat(sender("").execute(challenge.id())).isEqualTo(Result.NOT_CONFIGURED);
    assertThat(sent).isEmpty();
  }

  @Test
  void theConsumerHandlesOnlyItsEventAndSendsByAggregateId() {
    var challenge = open();
    var consumer = new SendRecruiterEmailChallengeConsumer(sender("https://x"));
    var event =
        new OutboxEvent(
            UUID.randomUUID(),
            RecruiterEmailChallengeRequested.AGGREGATE_TYPE,
            challenge.id(),
            1L,
            RecruiterEmailChallengeRequested.EVENT_TYPE,
            1,
            RecruiterEmailChallengeRequested.payload(challenge.id()),
            null);

    assertThat(consumer.name()).isEqualTo("auth-send-recruiter-email-challenge");
    assertThat(consumer.handles(RecruiterEmailChallengeRequested.EVENT_TYPE)).isTrue();
    assertThat(consumer.handles("otro.evento")).isFalse();
    consumer.consume(event);
    assertThat(sent).hasSize(1);
  }

  @Test
  void theExpiryJobRunsTheUseCaseAndSwallowsItsFailures() {
    var runs = new ArrayList<String>();
    new ExpireRecruiterEmailChallengesJob(
            () -> {
              runs.add("ok");
              return 0;
            })
        .run();
    new ExpireRecruiterEmailChallengesJob(
            () -> {
              throw new IllegalStateException("la base no responde");
            })
        .run();

    assertThat(runs).containsExactly("ok");
  }

  // ---- salida de la empresa ----

  @Test
  void leavingTheCompanyDropsOnlyTheVerificationThatDependedOnIt() {
    var departure = new RevokeCompanyVerificationOnDeparture(world.bases, world.change);
    AccountId byEmail = world.recruiter(RecruiterVerification.VERIFIED);
    AccountId byEndorsement = world.recruiter(RecruiterVerification.VERIFIED);
    AccountId byOperator = world.recruiter(RecruiterVerification.VERIFIED);
    AccountId legacy = world.recruiter(RecruiterVerification.VERIFIED);
    world.change.execute(
        new ChangeRecruiterVerificationCommand(byEmail, RecruiterVerification.UNVERIFIED));
    world.states.put(byEmail, RecruiterVerification.VERIFIED);
    world.bases.upsert(basis(byEmail, VerificationMethod.CORPORATE_EMAIL, acme));
    world.bases.upsert(basis(byEndorsement, VerificationMethod.ENDORSEMENT, acme));
    world.bases.upsert(basis(byOperator, VerificationMethod.OPERATOR, acme));

    for (AccountId account : List.of(byEmail, byEndorsement, byOperator, legacy)) {
      departure.apply(account, acme, VerificationWorld.NOW);
    }
    departure.apply(ana, UUID.randomUUID(), VerificationWorld.NOW);

    assertThat(world.states)
        .containsEntry(byEmail, RecruiterVerification.UNVERIFIED)
        .containsEntry(byEndorsement, RecruiterVerification.UNVERIFIED)
        .containsEntry(byOperator, RecruiterVerification.VERIFIED)
        .containsEntry(legacy, RecruiterVerification.VERIFIED)
        .containsEntry(ana, RecruiterVerification.VERIFIED);
  }

  @Test
  void aBasisOfAnotherCompanyIsNotDroppedWhenLeavingThisOne() {
    var departure = new RevokeCompanyVerificationOnDeparture(world.bases, world.change);
    AccountId byEmail = world.recruiter(RecruiterVerification.VERIFIED);
    world.bases.upsert(basis(byEmail, VerificationMethod.CORPORATE_EMAIL, UUID.randomUUID()));

    departure.apply(byEmail, acme, VerificationWorld.NOW);

    assertThat(world.states).containsEntry(byEmail, RecruiterVerification.VERIFIED);
  }

  private static VerificationBasis basis(
      AccountId account, VerificationMethod method, UUID company) {
    return new VerificationBasis(
        account,
        VerificationKind.COMPANY,
        method,
        company,
        method == VerificationMethod.OPERATOR ? account : null,
        method == VerificationMethod.ENDORSEMENT ? account : null,
        false,
        VerificationWorld.NOW);
  }
}
