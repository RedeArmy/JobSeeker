package com.usac.jobseeker.job.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.support.HiddenPostings;
import com.usac.jobseeker.job.domain.model.CandidateFacts;
import com.usac.jobseeker.job.domain.model.CandidateInvitation;
import com.usac.jobseeker.job.domain.model.EligibilityCases;
import com.usac.jobseeker.job.domain.model.EligibilityRule;
import com.usac.jobseeker.job.domain.model.Initiator;
import com.usac.jobseeker.job.domain.model.JobDetails;
import com.usac.jobseeker.job.domain.model.JobPosting;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import com.usac.jobseeker.job.domain.model.JobStatus;
import com.usac.jobseeker.job.domain.service.EligibilityEvaluator;
import com.usac.jobseeker.job.infrastructure.JobPostgres;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Las reglas contra PostgreSQL 17 (ADR-0032): se guardan y se leen sin perder nada, y el filtro del
 * listado ({@link EligibilitySql}) decide lo mismo que el evaluador de dominio para cada regla y
 * cada perfil de la matriz. Si alguien cambia uno y no el otro, esta prueba lo dice.
 */
class JdbcEligibilityTest {

  private static final Instant AT = Instant.parse("2026-12-04T10:00:00Z");
  private static final String HIDDEN_SQL =
      "select not exists (select 1 from job_postings p where p.id = :id and"
          + EligibilitySql.VISIBLE_TO_VIEWER
          + ")";

  private final JdbcClient jdbc = JdbcClient.create(JobPostgres.dataSource());
  private final JdbcJobPostingRepository postings = new JdbcJobPostingRepository(jdbc);
  private final JdbcEligibilityRulesRepository rules = new JdbcEligibilityRulesRepository(jdbc);
  private final JdbcCandidateInvitationRepository invitations =
      new JdbcCandidateInvitationRepository(jdbc);
  private AccountId owner;
  private AccountId viewer;

  @BeforeEach
  void accounts() {
    owner = account();
    viewer = account();
  }

  private AccountId account() {
    AccountId id = new AccountId(UUID.randomUUID());
    jdbc.sql("insert into accounts (id, is_recruiter_enabled) values (:id, true)")
        .param("id", id.value())
        .update();
    return id;
  }

  private JobPosting published() {
    JobPosting draft =
        JobPosting.create(
            new JobPostingId(UUID.randomUUID()),
            owner,
            JobDetails.of("Vacante", "d", null, null, null, null, null, null),
            AT);
    postings.insert(draft);
    JobPosting next = draft.transition(JobStatus.PUBLISHED, Initiator.OWNER, true, AT);
    assertThat(postings.updateIfVersion(next, draft.version())).isTrue();
    return next;
  }

  private boolean hiddenBySql(JobPostingId id, CandidateFacts facts) {
    return jdbc.sql(HIDDEN_SQL)
        .param("id", id.value())
        .param("viewer", viewer.value())
        .param("eligibilityFacts", EligibilityJson.facts(facts))
        .query(Boolean.class)
        .single();
  }

  @Test
  void theRulesAreStoredAndReadBackExactlyInOrder() {
    JobPosting posting = published();

    rules.replace(posting.id(), EligibilityCases.rules());

    assertThat(rules.findByPosting(posting.id())).isEqualTo(EligibilityCases.rules());
    rules.replace(posting.id(), List.of());
    assertThat(rules.findByPosting(posting.id())).isEmpty();
  }

  @Test
  void theListingFilterDecidesLikeTheEvaluatorForEveryRuleAndProfile() {
    List<String> mismatches = new ArrayList<>();
    for (EligibilityRule rule : EligibilityCases.rules()) {
      JobPosting posting = published();
      rules.replace(posting.id(), List.of(rule));
      for (CandidateFacts facts : EligibilityCases.facts()) {
        boolean expected = EligibilityEvaluator.evaluate(List.of(rule), facts, false).hidden();
        if (hiddenBySql(posting.id(), facts) != expected) {
          mismatches.add(rule.type() + " con " + facts);
        }
      }
    }

    assertThat(mismatches).isEmpty();
  }

  @Test
  void onlyActiveRulesThatAskToHideFilterTheListing() {
    JobPosting posting = published();
    EligibilityRule relocation = EligibilityCases.rules().get(8);
    rules.replace(
        posting.id(),
        List.of(
            new EligibilityRule(
                relocation.type(),
                true,
                false,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null),
            blockingOnly()));

    assertThat(hiddenBySql(posting.id(), CandidateFacts.NONE)).isFalse();
  }

  // BR-ELIG-10 y 13: la invitación vigente la muestra; revocada, deja de hacerlo.
  @Test
  void aCurrentInvitationShowsAHiddenPostingAndARevokedOneDoesNot() {
    JobPosting posting = published();
    rules.replace(posting.id(), List.of(EligibilityCases.rules().get(8)));
    assertThat(hiddenBySql(posting.id(), CandidateFacts.NONE)).isTrue();

    UUID profile = UUID.randomUUID();
    CandidateInvitation invitation =
        new CandidateInvitation(UUID.randomUUID(), posting.id(), viewer, profile, owner, AT);
    assertThat(invitations.insert(invitation)).isTrue();
    assertThat(hiddenBySql(posting.id(), CandidateFacts.NONE)).isFalse();
    assertThat(invitations.isInvited(posting.id(), viewer)).isTrue();

    assertThat(invitations.revoke(invitation.id(), AT.plusSeconds(1))).isTrue();
    assertThat(invitations.revoke(invitation.id(), AT.plusSeconds(2))).isFalse();
    assertThat(hiddenBySql(posting.id(), CandidateFacts.NONE)).isTrue();
    assertThat(invitations.isInvited(posting.id(), viewer)).isFalse();
  }

  // Una sola vigente por pareja: la segunda pierde la carrera sin error y sin duplicar.
  @Test
  void theInvitationsAreReadByProfilePostingAndCandidateAndOnlyOneIsActive() {
    JobPosting posting = published();
    UUID profile = UUID.randomUUID();
    CandidateInvitation first =
        new CandidateInvitation(UUID.randomUUID(), posting.id(), viewer, profile, owner, AT);
    CandidateInvitation twin =
        new CandidateInvitation(UUID.randomUUID(), posting.id(), viewer, profile, owner, AT);

    assertThat(invitations.insert(first)).isTrue();
    assertThat(invitations.insert(twin)).isFalse();

    assertThat(invitations.findActive(posting.id(), profile)).contains(first);
    assertThat(invitations.findActiveByPosting(posting.id())).containsExactly(first);
    assertThat(invitations.findActiveByCandidate(viewer)).containsExactly(first);
    assertThat(invitations.invitedAmong(posting.id(), List.of(viewer, owner)))
        .containsExactly(viewer);
    assertThat(invitations.invitedAmong(posting.id(), List.of())).isEmpty();
  }

  @Test
  void theListingAndItsCountLeaveOutWhatARuleHides() {
    JobPosting open = published();
    JobPosting hidden = published();
    rules.replace(hidden.id(), List.of(EligibilityCases.rules().get(8)));

    List<JobPostingId> seen =
        postings
            .findVisibleToCandidates(viewer, CandidateFacts.NONE, HiddenPostings.NONE, 0, 1000)
            .stream()
            .map(JobPosting::id)
            .toList();
    List<JobPostingId> seenByFit =
        postings
            .findVisibleToCandidates(viewer, EligibilityCases.fits(), HiddenPostings.NONE, 0, 1000)
            .stream()
            .map(JobPosting::id)
            .toList();

    assertThat(seen).contains(open.id()).doesNotContain(hidden.id());
    assertThat(seenByFit).contains(open.id(), hidden.id());
    // La base es compartida: otras pruebas dejan vacantes con reglas, así que se compara por cota.
    assertThat(
            postings.countVisibleToCandidates(viewer, EligibilityCases.fits(), HiddenPostings.NONE))
        .isGreaterThan(
            postings.countVisibleToCandidates(viewer, CandidateFacts.NONE, HiddenPostings.NONE));
  }

  private static EligibilityRule blockingOnly() {
    return new EligibilityRule(
        EligibilityCases.rules().get(0).type(),
        false,
        true,
        List.of("GT"),
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null);
  }
}
