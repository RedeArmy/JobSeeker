package com.usac.jobseeker.cv.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.auth.application.usecase.getmycompany.MyCompany;
import com.usac.jobseeker.auth.application.usecase.listrecruiters.ListRecruitersQuery;
import com.usac.jobseeker.auth.application.usecase.listrecruiters.RecruiterPage;
import com.usac.jobseeker.auth.application.usecase.listrecruiters.RecruiterSummary;
import com.usac.jobseeker.auth.application.usecase.reviewrecruiter.ReviewRecruiterCommand;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.StaleStateException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.model.RecruiterVerification;
import com.usac.jobseeker.cv.application.usecase.getapplicantprofiles.ApplicantProfile;
import java.security.Principal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.ui.ExtendedModelMap;

/** La pantalla de verificación: qué muestra de cada cuenta y cómo explica un rechazo. */
class OperatorRecruiterScreenControllerTest {

  private final UUID operator = UUID.randomUUID();
  private final Principal principal = operator::toString;
  private final UUID known = UUID.randomUUID();
  private final UUID unknown = UUID.randomUUID();
  private final List<ListRecruitersQuery> queries = new ArrayList<>();
  private final List<ReviewRecruiterCommand> reviewed = new ArrayList<>();
  private RuntimeException failure;
  private final List<
          com.usac.jobseeker.auth.application.usecase.verifyindependentrecruiter
              .VerifyIndependentRecruiterCommand>
      independents = new ArrayList<>();
  private RuntimeException independentFailure;

  private final OperatorRecruiterScreenController screen =
      new OperatorRecruiterScreenController(
          query -> {
            queries.add(query);
            return new RecruiterPage(
                List.of(summary(known), summary(unknown), summary(operator)), true);
          },
          command -> {
            if (failure != null) {
              throw failure;
            }
            reviewed.add(command);
            return true;
          },
          query ->
              List.of(new ApplicantProfile(known, "Ana", "Reclutadora", "ana@x.test", null, false)),
          account ->
              new MyCompany(
                  account.value().equals(known)
                      ? Optional.of(new MyCompany.Membership("Acme", false))
                      : Optional.empty(),
                  List.of(),
                  Optional.empty(),
                  List.of(),
                  List.of()),
          command -> {
            if (independentFailure != null) {
              throw independentFailure;
            }
            independents.add(command);
            return true;
          });

  private static RecruiterSummary summary(UUID account) {
    return new RecruiterSummary(new AccountId(account), Instant.parse("2026-12-01T10:00:00Z"));
  }

  @Test
  void eachAccountShowsItsIdentityAndCompanyButNoContact() {
    var model = new ExtendedModelMap();

    assertThat(screen.page(principal, "x", null, "self", model))
        .isEqualTo("cv/operator-recruiters");

    @SuppressWarnings("unchecked")
    var rows = (List<OperatorRecruiterScreenController.Row>) model.get("rows");
    assertThat(rows.get(0))
        .isEqualTo(
            new OperatorRecruiterScreenController.Row(
                known,
                "Ana",
                "Reclutadora",
                "Acme (pertenencia sin aprobar)",
                "2026-12-01",
                false,
                "Sin insignia",
                null,
                false));
    assertThat(rows.get(1).name()).isNull();
    assertThat(rows.get(1).company()).isNull();
    assertThat(rows.get(2).self()).isTrue();
    assertThat(rows.toString()).doesNotContain("ana@x.test");
    assertThat(queries.get(0).verification()).isEqualTo(RecruiterVerification.UNVERIFIED);
    assertThat(model)
        .containsEntry("status", "UNVERIFIED")
        .containsEntry("next", 1)
        .containsEntry("error", "No puedes decidir sobre tu propia cuenta.");
  }

  @Test
  void aDecisionIsTakenByTheCallerAndEachRefusalHasItsCode() {
    String id = known.toString();

    assertThat(screen.decide(principal, id, RecruiterVerification.VERIFIED, "UNVERIFIED"))
        .isEqualTo("redirect:/app/operator/recruiters?status=UNVERIFIED");
    assertThat(reviewed)
        .singleElement()
        .satisfies(c -> assertThat(c.operator().value()).isEqualTo(operator));

    failure =
        new ValidationFailedException(
            List.of(
                new com.usac.jobseeker.common.domain.error.FieldViolation(
                    "accountId", "SELF_REVIEW_FORBIDDEN")));
    assertThat(screen.decide(principal, id, RecruiterVerification.VERIFIED, "VERIFIED"))
        .endsWith("status=VERIFIED&error=self");
    failure = new StaleStateException();
    assertThat(screen.decide(principal, id, RecruiterVerification.VERIFIED, null))
        .endsWith("&error=stale");
    var decision = RecruiterVerification.VERIFIED;
    assertThatThrownBy(() -> screen.decide(principal, "x", decision, null))
        .isInstanceOf(NotFoundException.class);
    assertThat(screen.notFound()).isEqualTo("cv/operator-not-found");
  }

  // ADR-0029 enmienda 1: la acción de independiente y cada rechazo con su código.
  @Test
  void anIndependentVerificationIsTakenByTheCallerAndEachRefusalHasItsCode() {
    String id = known.toString();

    assertThat(screen.independent(principal, id, "UNVERIFIED"))
        .isEqualTo("redirect:/app/operator/recruiters?status=UNVERIFIED");
    assertThat(independents)
        .singleElement()
        .satisfies(c -> assertThat(c.operator().value()).isEqualTo(operator));

    independentFailure =
        new ValidationFailedException(
            List.of(
                new com.usac.jobseeker.common.domain.error.FieldViolation(
                    "accountId", "HAS_COMPANY")));
    assertThat(screen.independent(principal, id, "UNVERIFIED")).endsWith("&error=company");
    independentFailure =
        new ValidationFailedException(
            List.of(
                new com.usac.jobseeker.common.domain.error.FieldViolation(
                    "accountId", "SELF_REVIEW_FORBIDDEN")));
    assertThat(screen.independent(principal, id, "UNVERIFIED")).endsWith("&error=self");
    independentFailure = new StaleStateException();
    assertThat(screen.independent(principal, id, "UNVERIFIED")).endsWith("&error=stale");
    assertThatThrownBy(() -> screen.independent(principal, "x", null))
        .isInstanceOf(NotFoundException.class);
  }

  @Test
  void theLabelsOfEveryBadgeAndMethodAreFixedTexts() {
    for (var badge : com.usac.jobseeker.common.domain.model.RecruiterBadge.values()) {
      assertThat(OperatorRecruiterScreenController.badgeLabel(badge)).isNotBlank();
    }
    for (var method : com.usac.jobseeker.common.domain.model.VerificationMethod.values()) {
      assertThat(OperatorRecruiterScreenController.methodLabel(method)).isNotBlank();
    }
  }
}
