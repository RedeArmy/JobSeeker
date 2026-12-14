package com.usac.jobseeker.cv.application.usecase.decideexperienceproposal;

import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.support.ExperienceProposalStorePort;
import com.usac.jobseeker.cv.application.usecase.getmyprofessionalprofile.GetMyProfessionalProfileQuery;
import com.usac.jobseeker.cv.application.usecase.getmyprofessionalprofile.GetMyProfessionalProfileUseCase;
import com.usac.jobseeker.cv.application.usecase.getmyprofessionalprofile.ProfessionalProfileView;
import com.usac.jobseeker.cv.application.usecase.manageexperiences.AddExperienceCommand;
import com.usac.jobseeker.cv.application.usecase.manageexperiences.ManageExperiencesUseCase;
import com.usac.jobseeker.cv.application.usecase.manageexperiences.UpdateExperienceCommand;
import com.usac.jobseeker.cv.domain.model.Experience;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). */
public class DecideExperienceProposalService implements DecideExperienceProposalUseCase {

  private final ExperienceProposalStorePort proposals;
  private final GetMyProfessionalProfileUseCase profiles;
  private final ManageExperiencesUseCase experiences;
  private final Clock clock;

  public DecideExperienceProposalService(
      ExperienceProposalStorePort proposals,
      GetMyProfessionalProfileUseCase profiles,
      ManageExperiencesUseCase experiences,
      Clock clock) {
    this.proposals = Objects.requireNonNull(proposals, "proposals");
    this.profiles = Objects.requireNonNull(profiles, "profiles");
    this.experiences = Objects.requireNonNull(experiences, "experiences");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  @Transactional(readOnly = true)
  public ProposalsView pending(AccountId account) {
    var pending = proposals.pending(account);
    return pending.isEmpty()
        ? new ProposalsView(List.of(), List.of())
        : new ProposalsView(pending, profile(account).map(this::active).orElse(List.of()));
  }

  @Override
  @Transactional
  public void confirm(ConfirmExperienceCommand c) {
    proposals.findPending(c.accountId(), c.proposalId()).orElseThrow(NotFoundException::new);
    if (!proposals.decide(c.proposalId(), true, clock.instant())) {
      throw new NotFoundException();
    }
    ProfessionalProfileView current = profile(c.accountId()).orElseThrow(NotFoundException::new);
    List<Experience> open = active(current);
    ProfessionalProfileView after =
        experiences.add(
            new AddExperienceCommand(
                c.accountId(),
                current.version(),
                c.company(),
                c.title(),
                c.startDate(),
                c.endDate(),
                c.description(),
                c.term(),
                c.clientCompany(),
                c.details()));
    // D42: el sistema no cierra nada solo; solo lo que la persona dio por terminado.
    for (Map.Entry<UUID, LocalDate> ended : c.ended().entrySet()) {
      Experience previous =
          open.stream()
              .filter(e -> e.id().value().equals(ended.getKey()))
              .findFirst()
              .orElseThrow(NotFoundException::new);
      if (ended.getValue().isAfter(LocalDate.now(clock))) {
        throw new ValidationFailedException(List.of(new FieldViolation("endDate", "FUTURE_DATE")));
      }
      after =
          experiences.update(
              new UpdateExperienceCommand(
                  c.accountId(),
                  after.version(),
                  ended.getKey(),
                  previous.company(),
                  previous.title(),
                  previous.startDate(),
                  ended.getValue(),
                  previous.description(),
                  previous.term(),
                  previous.clientCompany(),
                  previous.details()));
    }
  }

  @Override
  @Transactional
  public void dismiss(AccountId account, UUID proposalId) {
    proposals.findPending(account, proposalId).orElseThrow(NotFoundException::new);
    proposals.decide(proposalId, false, clock.instant());
  }

  private Optional<ProfessionalProfileView> profile(AccountId account) {
    return profiles.execute(new GetMyProfessionalProfileQuery(account));
  }

  // Activo: sin fecha de fin o con una que aún no llega (D50).
  private List<Experience> active(ProfessionalProfileView view) {
    LocalDate today = LocalDate.now(clock);
    return view.collections().experiences().stream()
        .filter(e -> e.endDate() == null || e.endDate().isAfter(today))
        .toList();
  }
}
