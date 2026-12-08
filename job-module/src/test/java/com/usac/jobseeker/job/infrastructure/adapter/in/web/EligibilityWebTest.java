package com.usac.jobseeker.job.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.support.EligibilityRulesView;
import com.usac.jobseeker.job.application.usecase.geteligibilityrules.GetEligibilityRulesQuery;
import com.usac.jobseeker.job.application.usecase.listjobinvitations.JobInvitation;
import com.usac.jobseeker.job.application.usecase.listjobinvitations.ListJobInvitationsQuery;
import com.usac.jobseeker.job.application.usecase.listmyeligibilityinvitations.ListMyEligibilityInvitationsQuery;
import com.usac.jobseeker.job.application.usecase.listmyeligibilityinvitations.MyEligibilityInvitation;
import com.usac.jobseeker.job.application.usecase.manageeligibilityrules.ManageEligibilityRulesCommand;
import com.usac.jobseeker.job.application.usecase.revokeinvitation.RevokeInvitationCommand;
import com.usac.jobseeker.job.domain.model.EligibilityCases;
import com.usac.jobseeker.job.domain.model.EligibilityRule;
import com.usac.jobseeker.job.domain.model.JobDetails;
import com.usac.jobseeker.job.domain.model.JobPosting;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import com.usac.jobseeker.job.domain.model.SalaryPeriod;
import com.usac.jobseeker.job.domain.model.WorkModality;
import com.usac.jobseeker.job.domain.model.WorkSchedule;
import java.math.BigDecimal;
import java.security.Principal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Las reglas de elegibilidad y las invitaciones en la API y en palabras (BR-ELIG-01 a 13). */
class EligibilityWebTest {

  private static final Instant NOW = Instant.parse("2026-12-04T10:00:00Z");

  private final UUID caller = UUID.randomUUID();
  private final Principal principal = caller::toString;
  private final JobPostingId postingId = new JobPostingId(UUID.randomUUID());
  private final List<Object> received = new ArrayList<>();
  private final JobPosting posting =
      JobPosting.create(
          postingId,
          new AccountId(caller),
          JobDetails.of(
              "Backend",
              "Servicios",
              WorkModality.HYBRID,
              "GT",
              new BigDecimal("3000"),
              new BigDecimal("4500"),
              "USD",
              SalaryPeriod.MONTH),
          NOW);

  @Test
  void theRulesGoBothWaysWithoutLosingACriterion() {
    List<EligibilityRule> rules = EligibilityCases.rules();
    var controller =
        new EligibilityRulesController(
            query -> {
              received.add(query);
              return new EligibilityRulesView(posting, rules);
            },
            command -> {
              received.add(command);
              return new EligibilityRulesView(posting, rules);
            });

    var shown = controller.rules(principal, postingId.value().toString());
    assertThat(shown.jobPostingId()).isEqualTo(postingId.value().toString());
    assertThat(shown.version()).isEqualTo(posting.version());
    assertThat(shown.rules().get(0).countries()).containsExactly("GT", "SV");
    assertThat(shown.rules().get(1).countries()).isNull();
    assertThat(shown.rules().get(1).modalities()).isNull();

    var body =
        new EligibilityRulesContract.Replace(
            new ArrayList<>(Arrays.asList(shown.rules().get(0), null)), 4L);
    controller.replace(principal, postingId.value().toString(), body);

    assertThat(received.get(0))
        .isEqualTo(new GetEligibilityRulesQuery(new AccountId(caller), postingId));
    var command = (ManageEligibilityRulesCommand) received.get(1);
    assertThat(command.expectedVersion()).isEqualTo(4L);
    assertThat(command.rules()).hasSize(2);
    assertThat(command.rules().get(0)).isEqualTo(EligibilityCases.draftOf(rules.get(0)));
    assertThat(command.rules().get(1)).isNull();
    assertThat(new EligibilityRulesContract.Replace(null, 1L).drafts()).isEmpty();

    var noVersion = new EligibilityRulesContract.Replace(List.of(), null);
    String id = postingId.value().toString();
    assertThatThrownBy(() -> controller.replace(principal, id, noVersion))
        .isInstanceOf(ValidationFailedException.class);
    assertThatThrownBy(() -> controller.rules(principal, "no-es-uuid"))
        .isInstanceOf(NotFoundException.class);
  }

  @Test
  void invitationsAreListedRevokedAndShownToTheCandidate() {
    UUID profile = UUID.randomUUID();
    var invitation = new JobInvitation(profile, NOW);
    var mine = new MyEligibilityInvitation(postingId.value(), "Backend", NOW, true);
    var controller =
        new JobInvitationController(
            query -> {
              received.add(query);
              return List.of(invitation);
            },
            received::add,
            query -> {
              received.add(query);
              return List.of(mine);
            });
    String id = postingId.value().toString();

    assertThat(controller.invitations(principal, id)).containsExactly(invitation);
    controller.revoke(principal, id, profile.toString());
    assertThat(controller.myInvitations(principal)).containsExactly(mine);

    AccountId account = new AccountId(caller);
    assertThat(received)
        .containsExactly(
            new ListJobInvitationsQuery(account, postingId),
            new RevokeInvitationCommand(account, postingId, profile),
            new ListMyEligibilityInvitationsQuery(account));
    assertThatThrownBy(() -> controller.revoke(principal, id, "no-es-uuid"))
        .isInstanceOf(NotFoundException.class);
  }

  @Test
  void everyRuleReadsAsOneLine() {
    assertThat(EligibilityCases.rules().stream().map(JobLabels::rule))
        .containsExactly(
            "Residir en GT, SV",
            "Autorización para trabajar en US",
            "Formación terminada: Licenciatura o grado o más",
            "3 años de experiencia o más",
            "Buscar modalidad remoto o híbrido",
            "Jornada: Tiempo completo",
            "Idioma en en nivel B2 o más",
            "Idioma fr en nivel NATIVE o más",
            "Dispuesto a reubicarse",
            "Expectativa salarial de hasta 12000.5 GTQ al mes");
    assertThat(JobLabels.schedule(WorkSchedule.PART_TIME)).isEqualTo("Medio tiempo");
    assertThat(JobLabels.schedule(WorkSchedule.WEEKENDS)).isEqualTo("Fines de semana");
  }

  @Test
  void ruleErrorsAreExplainedInWords() {
    assertThat(
            JobMessages.describe(
                List.of(
                    new FieldViolation("rules[1]", "DUPLICATE"),
                    new FieldViolation("rules", "TOO_MANY"),
                    new FieldViolation("rules[0].type", "FIELD_NOT_FOR_TYPE"),
                    new FieldViolation("rules[2].countries[0]", "INVALID_COUNTRY"),
                    new FieldViolation("rules[3].minYears", "WHATEVER"))))
        .containsExactly(
            "Esa regla ya está en la lista (solo una por tipo, o por idioma).",
            "Una vacante admite como mucho 20 reglas.",
            "La regla trae un dato que no corresponde a su tipo.",
            "La regla no es un código de país válido (por ejemplo GT).",
            "La regla no es válida.");
  }
}
