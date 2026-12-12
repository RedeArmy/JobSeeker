package com.usac.jobseeker.auth.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.auth.application.usecase.enablerecruitercapability.EnableRecruiterCapabilityCommand;
import com.usac.jobseeker.auth.application.usecase.enablerecruitercapability.EnableRecruiterCapabilityResult;
import com.usac.jobseeker.auth.application.usecase.listrecruiters.ListRecruitersQuery;
import com.usac.jobseeker.auth.application.usecase.listrecruiters.RecruiterPage;
import com.usac.jobseeker.auth.application.usecase.listrecruiters.RecruiterSummary;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.model.RecruiterVerification;
import java.security.Principal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.ui.ExtendedModelMap;

/** Los adaptadores solo traducen: la cuenta sale siempre de la sesión o del token. */
class RecruiterCapabilityWebTest {

  private final UUID caller = UUID.randomUUID();
  private final Principal principal = caller::toString;
  private final List<EnableRecruiterCapabilityCommand> enabled = new ArrayList<>();
  private Optional<RecruiterVerification> verification = Optional.empty();

  private EnableRecruiterCapabilityResult grant(EnableRecruiterCapabilityCommand command) {
    enabled.add(command);
    return new EnableRecruiterCapabilityResult(true, RecruiterVerification.UNVERIFIED);
  }

  @Test
  void theApiGrantsItToTheCallerOfTheToken() {
    var response = new RecruiterCapabilityController(this::grant).enable(principal);

    assertThat(response.changed()).isTrue();
    assertThat(response.verification()).isEqualTo(RecruiterVerification.UNVERIFIED);
    assertThat(enabled)
        .singleElement()
        .satisfies(c -> assertThat(c.account().value()).isEqualTo(caller));
  }

  @Test
  void theScreenShowsTheStateAndActivatingReturnsToIt() {
    var screen = new RecruiterScreenController(this::grant, query -> verification);
    var model = new ExtendedModelMap();

    assertThat(screen.page(principal, model)).isEqualTo("auth/recruiter");
    assertThat(model.get("verification")).isNull();

    assertThat(screen.activate(principal)).isEqualTo("redirect:/app/account/recruiter");
    assertThat(enabled).hasSize(1);

    verification = Optional.of(RecruiterVerification.VERIFIED);
    screen.page(principal, model);
    assertThat(model).containsEntry("verification", "VERIFIED");
  }

  @Test
  void theOperatorListCarriesOnlyIdentifiersAndDates() {
    var queries = new ArrayList<ListRecruitersQuery>();
    var account = new AccountId(UUID.randomUUID());
    var controller =
        new RecruiterListController(
            query -> {
              queries.add(query);
              return new RecruiterPage(List.of(new RecruiterSummary(account, Instant.EPOCH)), true);
            });

    var response = controller.recruiters(principal, RecruiterVerification.SUSPENDED, 2, 10);

    assertThat(response.hasNext()).isTrue();
    assertThat(response.content())
        .containsExactly(
            new RecruiterListController.Response.Item(
                account.value().toString(), "1970-01-01T00:00:00Z", "NONE", null, false));
    assertThat(queries.get(0).operator().value()).isEqualTo(caller);
    assertThat(queries.get(0).page()).isEqualTo(2);
  }
}
