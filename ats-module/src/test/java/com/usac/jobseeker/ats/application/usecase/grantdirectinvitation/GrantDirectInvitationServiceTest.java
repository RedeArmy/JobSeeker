package com.usac.jobseeker.ats.application.usecase.grantdirectinvitation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.ats.application.support.ActorCapabilityPort;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Invitar a un sugerido pese a las reglas (BR-ELIG-09 a 12). */
class GrantDirectInvitationServiceTest {

  private final AccountId recruiter = new AccountId(UUID.randomUUID());
  private final AccountId candidate = new AccountId(UUID.randomUUID());
  private final UUID job = UUID.randomUUID();
  private final UUID profile = UUID.randomUUID();
  private boolean isRecruiter = true;
  private boolean suggested = true;
  private final List<String> invited = new ArrayList<>();
  private final List<String> metrics = new ArrayList<>();

  private final GrantDirectInvitationService service =
      new GrantDirectInvitationService(
          new ActorCapabilityPort() {
            @Override
            public boolean isCandidate(AccountId accountId) {
              return false;
            }

            @Override
            public boolean isRecruiter(AccountId accountId) {
              return isRecruiter;
            }
          },
          (who, posting, candidateProfile) -> {
            if (!suggested) {
              throw new NotFoundException();
            }
            return candidate;
          },
          (owner, posting, account, candidateProfile) -> {
            invited.add(
                owner.value() + ":" + posting + ":" + account.value() + ":" + candidateProfile);
            return new GrantedInvitation(UUID.randomUUID(), invited.size() == 1);
          },
          (useCase, outcome) -> metrics.add(outcome));

  private GrantedInvitation grant() {
    return service.execute(new GrantDirectInvitationCommand(recruiter, job, profile));
  }

  @Test
  void theSuggestedProfileIsResolvedAndTheInvitationIsLeftToJob() {
    assertThat(grant().created()).isTrue();
    assertThat(grant().created()).isFalse();

    assertThat(invited)
        .first()
        .isEqualTo(recruiter.value() + ":" + job + ":" + candidate.value() + ":" + profile);
    assertThat(metrics).containsExactly("invited", "already");
  }

  @Test
  void withoutTheRecruiterCapabilityOrAShownSuggestionNothingIsInvited() {
    isRecruiter = false;
    assertThatThrownBy(this::grant).isInstanceOf(ForbiddenCapabilityException.class);
    isRecruiter = true;
    suggested = false;
    assertThatThrownBy(this::grant).isInstanceOf(NotFoundException.class);

    assertThat(invited).isEmpty();
  }
}
