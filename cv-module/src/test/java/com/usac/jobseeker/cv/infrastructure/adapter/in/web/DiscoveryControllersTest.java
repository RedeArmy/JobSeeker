package com.usac.jobseeker.cv.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.usecase.decideexperienceproposal.ConfirmExperienceCommand;
import com.usac.jobseeker.cv.application.usecase.decideexperienceproposal.DecideExperienceProposalUseCase;
import com.usac.jobseeker.cv.application.usecase.decideexperienceproposal.ProposalsView;
import com.usac.jobseeker.cv.application.usecase.getcandidateidentities.CandidateIdentity;
import com.usac.jobseeker.cv.application.usecase.managecompanyexclusions.CompanyExclusion;
import com.usac.jobseeker.cv.application.usecase.managecompanyexclusions.ManageCompanyExclusionsUseCase;
import com.usac.jobseeker.cv.application.usecase.managerecruiterexclusions.ManageRecruiterExclusionsUseCase;
import com.usac.jobseeker.cv.application.usecase.managerecruiterexclusions.RecruiterExclusion;
import com.usac.jobseeker.cv.domain.model.EducationLevel;
import com.usac.jobseeker.cv.domain.model.EmploymentTerm;
import com.usac.jobseeker.cv.domain.model.Experience;
import com.usac.jobseeker.cv.domain.model.ExperienceProposal;
import com.usac.jobseeker.cv.domain.model.PositionRelationship;
import com.usac.jobseeker.cv.domain.model.PositionSchedule;
import com.usac.jobseeker.cv.domain.model.ProfileItemId;
import java.security.Principal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.ui.ConcurrentModel;

/** Las pantallas y la API del descubrimiento solo traducen a los casos de uso. */
class DiscoveryControllersTest {

  private final UUID caller = UUID.randomUUID();
  private final Principal principal = caller::toString;
  private final List<Object> calls = new ArrayList<>();
  private final UUID item = UUID.randomUUID();
  private final LocalDate day = LocalDate.of(2026, 12, 1);

  private final DecideExperienceProposalUseCase proposals =
      new DecideExperienceProposalUseCase() {
        @Override
        public ProposalsView pending(AccountId account) {
          return new ProposalsView(
              List.of(new ExperienceProposal(item, account, item, "Backend", "Acme", "d", day)),
              List.of(Experience.of(new ProfileItemId(item), "Antes", "QA", day, null, null)));
        }

        @Override
        public void confirm(ConfirmExperienceCommand command) {
          calls.add(command);
        }

        @Override
        public void dismiss(AccountId account, UUID proposalId) {
          calls.add(proposalId);
        }
      };

  private final ExperienceProposalScreenController screen =
      new ExperienceProposalScreenController(proposals);

  @Test
  void theProposalScreenReadsTheEndDatesOfThePositionsThatAreOver() {
    var model = new ConcurrentModel();
    var form =
        new ExperienceProposalScreenController.Form(
            "Acme", "Backend", day, null, "d", null, null, null, null);

    assertThat(screen.page(principal, model)).isEqualTo("cv/experience-proposals");
    assertThat(model.getAttribute("active")).asList().hasSize(1);
    String confirmed =
        screen.confirm(
            principal,
            item.toString(),
            form,
            Map.of("ended_" + item, "2026-11-30", "ended_" + UUID.randomUUID(), "", "title", "x"));

    assertThat(confirmed).endsWith("?confirmed");
    assertThat(((ConfirmExperienceCommand) calls.get(0)).ended())
        .isEqualTo(Map.of(item, LocalDate.of(2026, 11, 30)));
    var broken = Map.of("ended_" + item, "ayer");
    String proposal = item.toString();
    assertThatThrownBy(() -> screen.confirm(principal, proposal, form, broken))
        .isInstanceOf(NotFoundException.class);
    assertThat(screen.dismiss(principal, item.toString())).startsWith("redirect:");
  }

  @Test
  void theProposalScreenShowsItsErrors() {
    var model = new ConcurrentModel();
    var failure =
        new ValidationFailedException(List.of(new FieldViolation("endDate", "FUTURE_DATE")));

    assertThat(screen.invalid(principal, failure, model)).isEqualTo("cv/experience-proposals");
    assertThat(screen.gone(principal, model)).isEqualTo("cv/experience-proposals");
    assertThat(model.getAttribute("errors")).asList().hasSize(1);
    assertThat(screen.forbidden()).isEqualTo("cv/candidate-forbidden");
  }

  @Test
  void theProposalApiTranslatesBothWays() {
    var api = new ExperienceProposalController(proposals);

    var found = api.pending(principal);
    api.confirm(
        principal,
        item.toString(),
        new ExperienceProposalController.Confirmation(
            "Acme", "Backend", day, null, "d", null, null, null, null, null));
    api.dismiss(principal, item.toString());

    assertThat(found.proposals()).hasSize(1);
    assertThat(found.activePositions()).hasSize(1);
    assertThat(calls).hasSize(2);
  }

  @Test
  void theExclusionApiDelegates() {
    var api = new ContactExclusionController(companies(), recruiters());

    api.listCompanies(principal);
    api.excludeCompany(principal, new ContactExclusionController.CompanyRequest("Acme"));
    api.removeCompany(principal, item);
    api.listCandidates(principal);
    api.excludeCandidate(principal, item);
    api.removeCandidate(principal, item);

    assertThat(calls).containsExactly("list", "Acme", item, "list", "add", "remove");
  }

  @Test
  void theExcludedCandidatesScreenNamesWhoItCanAndHandlesItsErrors() {
    var named = new CandidateIdentity("Ana", null, null, List.of(), List.of());
    var excluded = new ExcludedCandidateScreenController(recruiters(), ids -> Map.of(item, named));
    var model = new ConcurrentModel();

    assertThat(excluded.page(principal, model)).isEqualTo("cv/excluded-candidates");
    assertThat(model.getAttribute("candidates")).asList().hasSize(2);
    assertThat(excluded.exclude(principal, item.toString())).startsWith("redirect:");
    assertThat(excluded.include(principal, item.toString())).startsWith("redirect:");
    assertThat(excluded.full(model)).isEqualTo("cv/excluded-candidates");
    assertThat(excluded.notFound(model)).isEqualTo("cv/excluded-candidates");
    assertThat(excluded.forbidden()).isEqualTo("cv/candidate-forbidden");
  }

  @Test
  void theCompanySuggestionsUseWhicheverFieldWasTyped() {
    var controller =
        new CompanySuggestionScreenController(
            typed -> {
              calls.add(typed);
              return List.of("Acme");
            });
    var model = new ConcurrentModel();

    assertThat(controller.suggestions(" ", "Ac", model))
        .isEqualTo("cv/company-suggestions :: options");
    controller.suggestions(null, null, model);

    assertThat(calls).containsExactly("Ac", "");
  }

  @Test
  void everyCodeHasALabel() {
    for (var level : EducationLevel.values()) {
      assertThat(ProfileLabels.level(level)).isNotBlank();
    }
    for (var term : EmploymentTerm.values()) {
      assertThat(ProfileLabels.term(term.name())).isNotBlank();
    }
    for (var schedule : PositionSchedule.values()) {
      assertThat(ProfileLabels.schedule(schedule.name())).isNotBlank();
    }
    for (var relationship : PositionRelationship.values()) {
      assertThat(ProfileLabels.relationship(relationship.name())).isNotBlank();
    }
  }

  private ManageCompanyExclusionsUseCase companies() {
    return new ManageCompanyExclusionsUseCase() {
      @Override
      public List<CompanyExclusion> list(AccountId candidate) {
        calls.add("list");
        return List.of();
      }

      @Override
      public List<CompanyExclusion> add(AccountId candidate, String companyName) {
        calls.add(companyName);
        return List.of();
      }

      @Override
      public List<CompanyExclusion> remove(AccountId candidate, UUID id) {
        calls.add(id);
        return List.of();
      }
    };
  }

  private ManageRecruiterExclusionsUseCase recruiters() {
    return new ManageRecruiterExclusionsUseCase() {
      @Override
      public List<RecruiterExclusion> list(AccountId recruiter) {
        calls.add("list");
        return List.of(
            new RecruiterExclusion(item, Instant.EPOCH),
            new RecruiterExclusion(UUID.randomUUID(), Instant.EPOCH));
      }

      @Override
      public void add(AccountId recruiter, UUID candidateProfileId) {
        calls.add("add");
      }

      @Override
      public void remove(AccountId recruiter, UUID candidateProfileId) {
        calls.add("remove");
      }
    };
  }
}
