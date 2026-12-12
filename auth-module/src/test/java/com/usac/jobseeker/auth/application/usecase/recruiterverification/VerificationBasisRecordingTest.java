package com.usac.jobseeker.auth.application.usecase.recruiterverification;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.auth.application.support.InMemoryVerificationBases;
import com.usac.jobseeker.auth.application.usecase.changerecruiterverification.ChangeRecruiterVerificationCommand;
import com.usac.jobseeker.auth.application.usecase.changerecruiterverification.ChangeRecruiterVerificationService;
import com.usac.jobseeker.auth.application.usecase.changerecruiterverification.RecruiterVerificationStorePort;
import com.usac.jobseeker.auth.domain.model.VerificationBasis;
import com.usac.jobseeker.auth.domain.model.VerificationKind;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.model.RecruiterVerification;
import com.usac.jobseeker.common.domain.model.VerificationMethod;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** La causa de la verificación se guarda con el estado, y al perderla se limpia con sus avales. */
class VerificationBasisRecordingTest {

  private static final Instant NOW = Instant.parse("2026-12-11T10:00:00Z");

  private final Map<AccountId, RecruiterVerification> states = new HashMap<>();
  private final InMemoryVerificationBases bases = new InMemoryVerificationBases();
  private final RecruiterVerificationStorePort store =
      new RecruiterVerificationStorePort() {
        @Override
        public Optional<RecruiterVerification> findOfRecruiter(AccountId id) {
          return Optional.ofNullable(states.get(id));
        }

        @Override
        public boolean updateIfCurrent(
            AccountId id, RecruiterVerification expected, RecruiterVerification target) {
          states.put(id, target);
          return true;
        }
      };
  private final ChangeRecruiterVerificationService change =
      new ChangeRecruiterVerificationService(
          store, bases, (useCase, outcome) -> {}, Clock.fixed(NOW, ZoneOffset.UTC));

  private final AccountId recruiter = new AccountId(UUID.randomUUID());
  private final AccountId colleague = new AccountId(UUID.randomUUID());

  @Test
  void verifyingWithoutABasisRecordsTheOperatorsCompanyOne() {
    states.put(recruiter, RecruiterVerification.UNVERIFIED);

    change.execute(
        new ChangeRecruiterVerificationCommand(recruiter, RecruiterVerification.VERIFIED));

    assertThat(bases.bases.get(recruiter).method()).isEqualTo(VerificationMethod.OPERATOR);
    assertThat(bases.bases.get(recruiter).kind()).isEqualTo(VerificationKind.COMPANY);
  }

  @Test
  void anExplicitBasisIsKeptAsGiven() {
    states.put(recruiter, RecruiterVerification.UNVERIFIED);
    var independent =
        new VerificationBasis(
            recruiter,
            VerificationKind.INDEPENDENT,
            VerificationMethod.INDEPENDENT_OPERATOR,
            null,
            colleague,
            null,
            false,
            NOW);

    change.execute(
        new ChangeRecruiterVerificationCommand(
            recruiter, RecruiterVerification.VERIFIED, independent));

    assertThat(bases.bases).containsEntry(recruiter, independent);
  }

  // D78: quien deja de estar verificado quita su causa y deja a sus avalados para revisión.
  @Test
  void losingTheVerificationRemovesTheBasisAndFlagsWhoWasEndorsed() {
    states.put(recruiter, RecruiterVerification.VERIFIED);
    states.put(colleague, RecruiterVerification.VERIFIED);
    bases.bases.put(recruiter, VerificationBasis.byOperator(recruiter, null, NOW));
    bases.bases.put(
        colleague,
        new VerificationBasis(
            colleague,
            VerificationKind.COMPANY,
            VerificationMethod.ENDORSEMENT,
            UUID.randomUUID(),
            null,
            recruiter,
            false,
            NOW));
    bases.endorsements.add(new AccountId[] {recruiter, colleague});

    change.execute(
        new ChangeRecruiterVerificationCommand(recruiter, RecruiterVerification.SUSPENDED));

    assertThat(bases.bases).doesNotContainKey(recruiter);
    assertThat(bases.bases.get(colleague).needsReview()).isTrue();
    assertThat(states).containsEntry(colleague, RecruiterVerification.VERIFIED);
    assertThat(bases.endorsements).isEmpty();
  }

  @Test
  void aCommandWithABasisOfAnotherAccountIsRejected() {
    var other = VerificationBasis.byOperator(colleague, null, NOW);

    org.assertj.core.api.Assertions.assertThatThrownBy(
            () ->
                new ChangeRecruiterVerificationCommand(
                    recruiter, RecruiterVerification.VERIFIED, other))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void staysVerifiedWithAnotherCauseChangesTheBasisButNotTheStateAndRepeatingItDoesNothing() {
    states.put(recruiter, RecruiterVerification.VERIFIED);
    bases.upsert(VerificationBasis.byOperator(recruiter, colleague, NOW));
    var independent =
        new VerificationBasis(
            recruiter,
            VerificationKind.INDEPENDENT,
            VerificationMethod.INDEPENDENT_OPERATOR,
            null,
            colleague,
            null,
            false,
            NOW);
    var command =
        new ChangeRecruiterVerificationCommand(
            recruiter, RecruiterVerification.VERIFIED, independent);

    assertThat(change.execute(command)).isTrue();
    assertThat(bases.bases.get(recruiter).kind()).isEqualTo(VerificationKind.INDEPENDENT);
    assertThat(change.execute(command)).isFalse();
    assertThat(states).containsEntry(recruiter, RecruiterVerification.VERIFIED);
  }
}
