package com.usac.jobseeker.cv.application.usecase.decideexperienceproposal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.support.ExperienceProposalStorePort;
import com.usac.jobseeker.cv.application.usecase.getmyprofessionalprofile.ProfessionalProfileView;
import com.usac.jobseeker.cv.application.usecase.manageexperiences.AddExperienceCommand;
import com.usac.jobseeker.cv.application.usecase.manageexperiences.ManageExperiencesUseCase;
import com.usac.jobseeker.cv.application.usecase.manageexperiences.RemoveExperienceCommand;
import com.usac.jobseeker.cv.application.usecase.manageexperiences.UpdateExperienceCommand;
import com.usac.jobseeker.cv.domain.model.Experience;
import com.usac.jobseeker.cv.domain.model.ExperienceProposal;
import com.usac.jobseeker.cv.domain.model.PositionDetails;
import com.usac.jobseeker.cv.domain.model.ProfileCollections;
import com.usac.jobseeker.cv.domain.model.ProfileItemId;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** ADR-0035 D13 y D42: nada entra sin confirmar, y ningún puesto se cierra solo. */
class DecideExperienceProposalServiceTest {

  private static final Instant NOW = Instant.parse("2026-12-14T10:00:00Z");
  private static final LocalDate START = LocalDate.of(2026, 12, 1);

  private final AccountId account = new AccountId(UUID.randomUUID());
  private final ProfileItemId open = new ProfileItemId(UUID.randomUUID());
  private final ExperienceProposal proposal =
      new ExperienceProposal(
          UUID.randomUUID(), account, UUID.randomUUID(), "Backend", "Acme", "d", START);

  private final List<Object> commands = new ArrayList<>();
  private final List<Boolean> decisions = new ArrayList<>();
  private List<ExperienceProposal> pending = List.of(proposal);
  private boolean decidable = true;

  private final ProfessionalProfileView view =
      new ProfessionalProfileView(
          UUID.randomUUID(),
          "Ana",
          null,
          null,
          3,
          NOW,
          new ProfileCollections(
              List.of(
                  Experience.of(open, "Antes", "QA", LocalDate.of(2020, 1, 1), null, null),
                  Experience.of(
                      new ProfileItemId(UUID.randomUUID()),
                      "Cerrado",
                      "QA",
                      LocalDate.of(2018, 1, 1),
                      LocalDate.of(2019, 1, 1),
                      null)),
              List.of(),
              List.of(),
              List.of()));

  private final ExperienceProposalStorePort store =
      new ExperienceProposalStorePort() {
        @Override
        public void insertIfAbsent(ExperienceProposal added, Instant now) {
          commands.add(added);
        }

        @Override
        public List<ExperienceProposal> pending(AccountId of) {
          return pending;
        }

        @Override
        public Optional<ExperienceProposal> findPending(AccountId of, UUID id) {
          return pending.stream().filter(p -> p.id().equals(id)).findFirst();
        }

        @Override
        public boolean decide(UUID id, boolean accepted, Instant now) {
          decisions.add(accepted);
          return decidable;
        }

        @Override
        public void deletePending(UUID applicationId) {
          commands.add(applicationId);
        }
      };

  private final DecideExperienceProposalService service =
      new DecideExperienceProposalService(
          store,
          query -> Optional.of(view),
          new ManageExperiencesUseCase() {
            @Override
            public ProfessionalProfileView add(AddExperienceCommand command) {
              commands.add(command);
              return view;
            }

            @Override
            public ProfessionalProfileView update(UpdateExperienceCommand command) {
              commands.add(command);
              return view;
            }

            @Override
            public ProfessionalProfileView remove(RemoveExperienceCommand command) {
              throw new AssertionError("no se borra nada");
            }
          },
          Clock.fixed(NOW, ZoneOffset.UTC));

  @Test
  void theViewAsksOnlyAboutPositionsStillOpen() {
    ProposalsView found = service.pending(account);

    assertThat(found.proposals()).containsExactly(proposal);
    assertThat(found.active()).extracting(Experience::id).containsExactly(open);
    pending = List.of();
    assertThat(service.pending(account).active()).isEmpty();
  }

  @Test
  void confirmingAddsTheJobAndClosesOnlyWhatThePersonSays() {
    service.confirm(command(Map.of(open.value(), START)));

    assertThat(decisions).containsExactly(true);
    assertThat(commands).hasSize(2);
    assertThat(((AddExperienceCommand) commands.get(0)).company()).isEqualTo("Acme");
    assertThat(((UpdateExperienceCommand) commands.get(1)).endDate()).isEqualTo(START);
  }

  @Test
  void aFutureEndDateOrAnUnknownPositionIsRefused() {
    var future = command(Map.of(open.value(), LocalDate.of(2027, 1, 1)));
    var unknown = command(Map.of(UUID.randomUUID(), START));

    assertThatThrownBy(() -> service.confirm(future)).isInstanceOf(ValidationFailedException.class);
    assertThatThrownBy(() -> service.confirm(unknown)).isInstanceOf(NotFoundException.class);
  }

  @Test
  void aProposalAlreadyDecidedIsNotFound() {
    decidable = false;
    var confirmation = command(Map.of());

    assertThatThrownBy(() -> service.confirm(confirmation)).isInstanceOf(NotFoundException.class);
    assertThat(commands).isEmpty();
  }

  @Test
  void dismissingDecidesWithoutTouchingTheProfile() {
    service.dismiss(account, proposal.id());

    assertThat(decisions).containsExactly(false);
    assertThat(commands).isEmpty();
    UUID other = UUID.randomUUID();
    assertThatThrownBy(() -> service.dismiss(account, other)).isInstanceOf(NotFoundException.class);
  }

  private ConfirmExperienceCommand command(Map<UUID, LocalDate> ended) {
    return new ConfirmExperienceCommand(
        account,
        proposal.id(),
        "Acme",
        "Backend",
        START,
        null,
        "d",
        null,
        null,
        new PositionDetails(null, null),
        ended);
  }
}
