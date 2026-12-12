package com.usac.jobseeker.auth.application.usecase.verification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.auth.application.usecase.endorserecruiter.EndorseRecruiterCommand;
import com.usac.jobseeker.auth.application.usecase.endorserecruiter.EndorseRecruiterService;
import com.usac.jobseeker.auth.application.usecase.expirerecruiteremailchallenges.ExpireRecruiterEmailChallengesService;
import com.usac.jobseeker.auth.application.usecase.managecompanyemaildomains.ManageCompanyEmailDomainsCommand;
import com.usac.jobseeker.auth.application.usecase.managecompanyemaildomains.ManageCompanyEmailDomainsService;
import com.usac.jobseeker.auth.application.usecase.verifyindependentrecruiter.VerifyIndependentRecruiterCommand;
import com.usac.jobseeker.auth.application.usecase.verifyindependentrecruiter.VerifyIndependentRecruiterService;
import com.usac.jobseeker.auth.domain.model.RecruiterEmailChallenge;
import com.usac.jobseeker.auth.domain.model.VerificationBasis;
import com.usac.jobseeker.auth.domain.model.VerificationKind;
import com.usac.jobseeker.common.domain.error.AlreadyExistsException;
import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.model.RecruiterBadge;
import com.usac.jobseeker.common.domain.model.RecruiterVerification;
import com.usac.jobseeker.common.domain.model.VerificationMethod;
import java.time.Duration;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** ADR-0029 enmienda 1: aval de un colega, independiente verificado y dominios de empresa. */
class EndorsementAndIndependentTest {

  private final VerificationWorld world = new VerificationWorld();
  private UUID acme;
  private AccountId ana;
  private AccountId luis;
  private AccountId operator;
  private EndorseRecruiterService endorse;
  private VerifyIndependentRecruiterService independent;
  private ManageCompanyEmailDomainsService domains;

  @BeforeEach
  void setUp() {
    acme = world.company("acme.com");
    ana = world.recruiter(RecruiterVerification.VERIFIED);
    luis = world.recruiter(RecruiterVerification.UNVERIFIED);
    world.join(ana, acme);
    world.join(luis, acme);
    operator = world.recruiter(RecruiterVerification.VERIFIED);
    world.operators.add(operator);
    endorse = endorser(2);
    independent =
        new VerifyIndependentRecruiterService(
            world.operators::contains,
            world.flags,
            world.read,
            world.companies,
            world.change,
            world.audits::add,
            (useCase, outcome) -> world.metrics.add(outcome),
            world.clock);
    domains =
        new ManageCompanyEmailDomainsService(
            world.operators::contains,
            world.domainStore,
            world.flags,
            world.audits::add,
            (useCase, outcome) -> world.metrics.add(outcome),
            Set.of("gmail.com"),
            world.clock);
  }

  private EndorseRecruiterService endorser(int max) {
    return new EndorseRecruiterService(
        world.flags,
        world.read,
        world.bases,
        world.companies,
        world.endorsementStore,
        world.change,
        world.audits::add,
        (useCase, outcome) -> world.metrics.add(outcome),
        world.clock,
        max);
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

  @Test
  void aVerifiedColleagueEndorsesAndTheEndorsedGetsTheCompanyBadge() {
    endorse.execute(new EndorseRecruiterCommand(ana, luis, false));

    assertThat(world.states).containsEntry(luis, RecruiterVerification.VERIFIED);
    VerificationBasis basis = world.bases.bases.get(luis);
    assertThat(basis.method()).isEqualTo(VerificationMethod.ENDORSEMENT);
    assertThat(basis.endorsedBy()).isEqualTo(ana);
    assertThat(basis.kind().badge()).isEqualTo(RecruiterBadge.COMPANY);
  }

  @Test
  void anEndorsedAccountCannotEndorseAnotherOne() {
    endorse.execute(new EndorseRecruiterCommand(ana, luis, false));
    AccountId eva = world.recruiter(RecruiterVerification.UNVERIFIED);
    world.join(eva, acme);

    var chain = new EndorseRecruiterCommand(luis, eva, false);
    assertThatThrownBy(() -> endorse.execute(chain))
        .isInstanceOf(ForbiddenCapabilityException.class);
  }

  @Test
  void aColleagueOfAnotherCompanyOrNoneDoesNotExist() {
    AccountId other = world.recruiter(RecruiterVerification.UNVERIFIED);
    world.join(other, world.company("otra.com"));
    AccountId lone = world.recruiter(RecruiterVerification.UNVERIFIED);

    var abroad = new EndorseRecruiterCommand(ana, other, false);
    var alone = new EndorseRecruiterCommand(ana, lone, false);
    assertThatThrownBy(() -> endorse.execute(abroad)).isInstanceOf(NotFoundException.class);
    assertThatThrownBy(() -> endorse.execute(alone)).isInstanceOf(NotFoundException.class);
  }

  @Test
  void selfEndorsementAlreadyVerifiedTargetAndTheLimitAreRefusedWithCodes() {
    assertThat(codeOf(() -> endorse.execute(new EndorseRecruiterCommand(ana, ana, false))))
        .isEqualTo("SELF");

    AccountId peer = world.recruiter(RecruiterVerification.VERIFIED);
    world.join(peer, acme);
    assertThat(codeOf(() -> endorse.execute(new EndorseRecruiterCommand(ana, peer, false))))
        .isEqualTo("NOT_ENDORSABLE");

    AccountId b = world.recruiter(RecruiterVerification.UNVERIFIED);
    AccountId c = world.recruiter(RecruiterVerification.UNVERIFIED);
    world.join(b, acme);
    world.join(c, acme);
    endorse.execute(new EndorseRecruiterCommand(ana, luis, false));
    endorse.execute(new EndorseRecruiterCommand(ana, b, false));
    assertThat(codeOf(() -> endorse.execute(new EndorseRecruiterCommand(ana, c, false))))
        .isEqualTo("LIMIT_REACHED");
  }

  @Test
  void revokingAnEndorsementFlagsTheEndorsedForReviewWithoutSuspendingIt() {
    endorse.execute(new EndorseRecruiterCommand(ana, luis, false));

    endorse.execute(new EndorseRecruiterCommand(ana, luis, true));

    assertThat(world.states).containsEntry(luis, RecruiterVerification.VERIFIED);
    assertThat(world.bases.bases.get(luis).needsReview()).isTrue();
    var again = new EndorseRecruiterCommand(ana, luis, true);
    assertThatThrownBy(() -> endorse.execute(again)).isInstanceOf(NotFoundException.class);
  }

  @Test
  void theFlagOffHidesEndorsement() {
    world.flagOn = false;

    var command = new EndorseRecruiterCommand(ana, luis, false);
    assertThatThrownBy(() -> endorse.execute(command)).isInstanceOf(NotFoundException.class);
  }

  @Test
  void anOperatorVerifiesAnIndependentWithoutCompanyAndItGetsItsOwnBadge() {
    AccountId free = world.recruiter(RecruiterVerification.UNVERIFIED);

    assertThat(independent.execute(new VerifyIndependentRecruiterCommand(operator, free))).isTrue();

    var basis = world.bases.bases.get(free);
    assertThat(basis.kind()).isEqualTo(VerificationKind.INDEPENDENT);
    assertThat(basis.kind().badge()).isEqualTo(RecruiterBadge.INDEPENDENT);
    assertThat(basis.decidedBy()).isEqualTo(operator);
    assertThat(world.audits)
        .singleElement()
        .satisfies(a -> assertThat(a.action()).isEqualTo("RECRUITER_VERIFIED_INDEPENDENT"));
    assertThat(independent.execute(new VerifyIndependentRecruiterCommand(operator, free)))
        .isFalse();
  }

  @Test
  void anIndependentIsRefusedForCompanyMembersSelfAndHiddenFromNonOperators() {
    assertThat(
            codeOf(
                () -> independent.execute(new VerifyIndependentRecruiterCommand(operator, luis))))
        .isEqualTo("HAS_COMPANY");
    assertThat(
            codeOf(
                () ->
                    independent.execute(new VerifyIndependentRecruiterCommand(operator, operator))))
        .isEqualTo("SELF_REVIEW_FORBIDDEN");

    var byNobody = new VerifyIndependentRecruiterCommand(ana, luis);
    var ghost = new VerifyIndependentRecruiterCommand(operator, new AccountId(UUID.randomUUID()));
    assertThatThrownBy(() -> independent.execute(byNobody)).isInstanceOf(NotFoundException.class);
    assertThatThrownBy(() -> independent.execute(ghost)).isInstanceOf(NotFoundException.class);
  }

  @Test
  void domainsAreAddedNormalisedAuditedAndNeverGeneric() {
    UUID beta = world.company();

    assertThat(
            domains.execute(
                new ManageCompanyEmailDomainsCommand(operator, beta, " Beta.COM ", true)))
        .containsExactly("beta.com");
    assertThat(
            domains.execute(new ManageCompanyEmailDomainsCommand(operator, beta, "beta.com", true)))
        .containsExactly("beta.com");
    assertThat(world.audits)
        .singleElement()
        .satisfies(a -> assertThat(a.details()).containsEntry("domain", "beta.com"));

    var generic = new ManageCompanyEmailDomainsCommand(operator, beta, "gmail.com", true);
    var taken = new ManageCompanyEmailDomainsCommand(operator, beta, "acme.com", true);
    var nobody = new ManageCompanyEmailDomainsCommand(operator, UUID.randomUUID(), "x.com", true);
    assertThatThrownBy(() -> domains.execute(generic))
        .isInstanceOf(ValidationFailedException.class);
    assertThatThrownBy(() -> domains.execute(taken)).isInstanceOf(AlreadyExistsException.class);
    assertThatThrownBy(() -> domains.execute(nobody)).isInstanceOf(NotFoundException.class);

    assertThat(
            domains.execute(
                new ManageCompanyEmailDomainsCommand(operator, beta, "beta.com", false)))
        .isEmpty();
    var gone = new ManageCompanyEmailDomainsCommand(operator, beta, "beta.com", false);
    assertThatThrownBy(() -> domains.execute(gone)).isInstanceOf(NotFoundException.class);
  }

  @Test
  void domainManagementDoesNotExistForNonOperatorsOrWithTheFlagOff() {
    var byRecruiter = new ManageCompanyEmailDomainsCommand(ana, acme, "x.com", true);
    assertThatThrownBy(() -> domains.execute(byRecruiter)).isInstanceOf(NotFoundException.class);

    world.flagOn = false;
    var off = new ManageCompanyEmailDomainsCommand(operator, acme, "x.com", true);
    assertThatThrownBy(() -> domains.execute(off)).isInstanceOf(NotFoundException.class);
  }

  @Test
  void expiringChallengesIsIdempotentAndOnlyTouchesTheOverdueOnes() {
    var service =
        new ExpireRecruiterEmailChallengesService(
            world.challengeStore,
            (useCase, outcome) -> world.metrics.add(outcome),
            world.clock,
            10);
    var open =
        RecruiterEmailChallenge.open(
            UUID.randomUUID(),
            luis,
            acme,
            "luis@acme.com",
            VerificationWorld.NOW.minus(Duration.ofDays(2)),
            VerificationWorld.NOW.minusSeconds(1));
    world.challenges.put(open.id(), open);

    assertThat(service.execute()).isEqualTo(1);
    assertThat(service.execute()).isZero();
    assertThat(world.challenges.get(open.id()).status())
        .isEqualTo(RecruiterEmailChallenge.Status.EXPIRED);
  }
}
