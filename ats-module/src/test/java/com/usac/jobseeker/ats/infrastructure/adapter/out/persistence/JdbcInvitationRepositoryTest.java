package com.usac.jobseeker.ats.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.ats.application.usecase.requestcandidatecontact.ContactLedgerPort;
import com.usac.jobseeker.ats.domain.model.Application;
import com.usac.jobseeker.ats.domain.model.ApplicationId;
import com.usac.jobseeker.ats.domain.model.RecontactInvitation;
import com.usac.jobseeker.ats.infrastructure.AtsPostgres;
import com.usac.jobseeker.ats.infrastructure.AtsPostgres.Parties;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Las invitaciones y los postulantes de unas vacantes contra PostgreSQL 17 (ADR-0032). */
class JdbcInvitationRepositoryTest {

  private static final Instant NOW = Instant.parse("2026-11-29T10:00:00Z");

  private final JdbcClient jdbc = JdbcClient.create(AtsPostgres.dataSource());
  private final JdbcInvitationRepository store = new JdbcInvitationRepository(jdbc);
  private final JdbcApplicationRepository applications = new JdbcApplicationRepository(jdbc);
  private final Parties parties = AtsPostgres.parties(jdbc);

  private UUID applied() {
    var submission =
        Application.submit(
            new ApplicationId(UUID.randomUUID()),
            parties.profile(),
            new AccountId(parties.account()),
            parties.job(),
            parties.cvFile(),
            UUID.randomUUID(),
            NOW);
    applications.insertIfNoneOpen(submission.application(), submission.change());
    return submission.application().id().value();
  }

  private RecontactInvitation invitation(UUID job) {
    UUID recruiter = AtsPostgres.parties(jdbc).account();
    return new RecontactInvitation(
        UUID.randomUUID(),
        new AccountId(recruiter),
        new AccountId(parties.account()),
        job,
        RecontactInvitation.Status.PENDING,
        NOW);
  }

  @Test
  void theApplicantsOfSomePostingsAreListedOnceAndAreAlreadyInProcess() {
    applied();
    AccountId candidate = new AccountId(parties.account());

    assertThat(store.applicantsOf(List.of(parties.job()), 10)).containsExactly(candidate);
    assertThat(store.applicantsOf(List.of(), 10)).isEmpty();
    assertThat(store.alreadyInProcess(candidate, parties.job())).isTrue();
    assertThat(store.alreadyInProcess(candidate, UUID.randomUUID())).isFalse();
  }

  @Test
  void oneInvitationPerCandidateAndPostingDecidedOnce() {
    UUID application = applied();
    RecontactInvitation first = invitation(parties.job());

    assertThat(store.insert(first)).isTrue();
    assertThat(store.insert(invitation(parties.job()))).isFalse();
    assertThat(store.pendingOf(first.candidate())).containsExactly(first);
    assertThat(store.find(first.id())).contains(first);
    assertThat(store.decide(first.id(), RecontactInvitation.Status.ACCEPTED, application, NOW))
        .isTrue();
    assertThat(store.decide(first.id(), RecontactInvitation.Status.DECLINED, null, NOW)).isFalse();
    assertThat(store.pendingOf(first.candidate())).isEmpty();
    RecontactInvitation second = invitation(AtsPostgres.job(jdbc, first.recruiter().value()));
    store.insert(second);
    assertThat(store.decide(second.id(), RecontactInvitation.Status.DECLINED, null, NOW)).isTrue();
  }

  // BR-VIS-12: el origen se guarda y vuelve; comparte el límite de una por candidato y vacante.
  @Test
  void aSuggestionInvitationKeepsItsOriginAndSharesTheOnePerPairLimit() {
    RecontactInvitation recontact = invitation(parties.job());
    RecontactInvitation suggestion =
        new RecontactInvitation(
            UUID.randomUUID(),
            recontact.recruiter(),
            recontact.candidate(),
            AtsPostgres.job(jdbc, recontact.recruiter().value()),
            RecontactInvitation.Status.PENDING,
            NOW,
            RecontactInvitation.Origin.SUGGESTION);

    assertThat(store.insert(suggestion)).isTrue();
    assertThat(store.find(suggestion.id()))
        .get()
        .extracting(RecontactInvitation::origin)
        .isEqualTo(RecontactInvitation.Origin.SUGGESTION);
    assertThat(
            store.insert(
                new RecontactInvitation(
                    UUID.randomUUID(),
                    recontact.recruiter(),
                    recontact.candidate(),
                    suggestion.jobPostingId(),
                    RecontactInvitation.Status.PENDING,
                    NOW)))
        .as("otra invitación al mismo par, de recontacto")
        .isFalse();
  }

  // BR-MSG-06: solo cuentan las solicitudes a sugeridos dentro de la ventana, y aparte las enviadas
  // a
  // quien estaba «No disponible».
  @Test
  void theContactLedgerCountsTheRecentSuggestionRequestsOfOneRecruiter() {
    RecontactInvitation old = invitation(parties.job());
    AccountId recruiter = old.recruiter();
    var suggestion =
        new RecontactInvitation(
            UUID.randomUUID(),
            recruiter,
            old.candidate(),
            AtsPostgres.job(jdbc, recruiter.value()),
            RecontactInvitation.Status.PENDING,
            NOW,
            RecontactInvitation.Origin.SUGGESTION);
    store.insert(old);
    store.insert(suggestion);
    store.lock(recruiter);

    assertThat(store.since(recruiter, NOW.minusSeconds(1)))
        .isEqualTo(new ContactLedgerPort.Sent(1, 0));
    store.markToUnavailable(suggestion.id());
    assertThat(store.since(recruiter, NOW.minusSeconds(1)))
        .isEqualTo(new ContactLedgerPort.Sent(1, 1));
    assertThat(store.since(recruiter, NOW)).isEqualTo(new ContactLedgerPort.Sent(0, 0));
  }
}
