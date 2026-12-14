package com.usac.jobseeker.ats.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.ats.application.usecase.getcompanyhistory.CompanyHistory;
import com.usac.jobseeker.ats.application.usecase.getcompanyhistory.GetCompanyHistoryUseCase;
import com.usac.jobseeker.ats.application.usecase.managesavedcandidates.ManageSavedCandidatesUseCase;
import com.usac.jobseeker.ats.application.usecase.managesavedcandidates.SavedCandidate;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.security.Principal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.ui.ConcurrentModel;

/** La API y la pantalla solo traducen a los casos de uso. */
class SavedCandidateControllersTest {

  private final UUID caller = UUID.randomUUID();
  private final Principal principal = caller::toString;
  private final List<String> calls = new ArrayList<>();
  private final CompanyHistory found = new CompanyHistory("Ana", List.of());

  private final ManageSavedCandidatesUseCase saved =
      new ManageSavedCandidatesUseCase() {
        @Override
        public UUID saveSuggested(AccountId recruiter, UUID job, UUID profile) {
          calls.add("suggested");
          return profile;
        }

        @Override
        public UUID saveApplicant(AccountId recruiter, UUID application) {
          calls.add("applicant");
          return application;
        }

        @Override
        public List<SavedCandidate> list(AccountId recruiter) {
          calls.add("list");
          return List.of();
        }

        @Override
        public void remove(AccountId recruiter, UUID id) {
          calls.add("remove");
        }
      };

  private final GetCompanyHistoryUseCase history =
      new GetCompanyHistoryUseCase() {
        @Override
        public CompanyHistory ofSuggested(AccountId recruiter, UUID job, UUID profile) {
          calls.add("ofSuggested");
          return found;
        }

        @Override
        public CompanyHistory ofSaved(AccountId recruiter, UUID savedId) {
          calls.add("ofSaved");
          return found;
        }

        @Override
        public CompanyHistory ofApplicant(AccountId recruiter, UUID application) {
          calls.add("ofApplicant");
          return found;
        }
      };

  private final SavedCandidateController api = new SavedCandidateController(saved, history);
  private final SavedCandidateScreenController screen =
      new SavedCandidateScreenController(saved, history);

  private final String id = UUID.randomUUID().toString();

  @Test
  void theApiSavesFromAnApplicationOrASuggestion() {
    api.save(principal, new SavedCandidateController.SaveRequest(null, null, id));
    api.save(principal, new SavedCandidateController.SaveRequest(id, id, null));

    assertThat(calls).containsExactly("applicant", "suggested");
    var incomplete = new SavedCandidateController.SaveRequest(id, null, null);
    assertThatThrownBy(() -> api.save(principal, incomplete))
        .isInstanceOf(ValidationFailedException.class);
  }

  @Test
  void theApiListsRemovesAndReadsTheHistoryByAnyOfTheThreeWays() {
    api.list(principal);
    api.remove(principal, id);
    api.history(principal, null, null, id, null);
    api.history(principal, null, null, null, id);
    api.history(principal, id, id, null, null);

    assertThat(calls).containsExactly("list", "remove", "ofSaved", "ofApplicant", "ofSuggested");
  }

  @Test
  void theScreenDoesTheSameAndAnswersWithAMessage() {
    var model = new ConcurrentModel();

    assertThat(screen.list(principal, "saved", model)).isEqualTo("ats/saved-candidates");
    assertThat(model.getAttribute("message")).isEqualTo("Candidato guardado.");
    assertThat(screen.save(principal, null, null, id)).endsWith("message=saved");
    assertThat(screen.save(principal, id, id, null)).endsWith("message=saved");
    assertThat(screen.remove(principal, id)).endsWith("message=removed");
    assertThat(screen.history(principal, null, null, id, null, model))
        .isEqualTo("ats/company-history");
    screen.history(principal, null, null, null, id, model);
    screen.history(principal, id, id, null, null, model);
    assertThat(model.getAttribute("history")).isEqualTo(found);
    assertThat(screen.full()).endsWith("message=full");
    assertThat(screen.notFound()).isEqualTo("ats/not-found");
    assertThat(screen.forbidden()).isEqualTo("ats/forbidden");
    assertThat(calls)
        .containsExactly(
            "list", "applicant", "suggested", "remove", "ofSaved", "ofApplicant", "ofSuggested");
  }
}
