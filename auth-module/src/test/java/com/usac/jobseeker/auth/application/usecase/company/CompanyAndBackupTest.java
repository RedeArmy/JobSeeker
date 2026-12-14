package com.usac.jobseeker.auth.application.usecase.company;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.auth.application.support.BackupEligibility;
import com.usac.jobseeker.auth.application.support.BackupLinks;
import com.usac.jobseeker.auth.application.support.CompanyDeparture;
import com.usac.jobseeker.auth.application.support.NoticeStorePort;
import com.usac.jobseeker.auth.application.usecase.acceptbackup.AcceptBackupCommand;
import com.usac.jobseeker.auth.application.usecase.acceptbackup.AcceptBackupService;
import com.usac.jobseeker.auth.application.usecase.configurebackup.ConfigureBackupCommand;
import com.usac.jobseeker.auth.application.usecase.configurebackup.ConfigureBackupService;
import com.usac.jobseeker.auth.application.usecase.getmycompany.GetMyCompanyService;
import com.usac.jobseeker.auth.application.usecase.getrecruiterverification.RecruiterVerificationReadPort;
import com.usac.jobseeker.auth.application.usecase.getsuccessionplan.GetSuccessionPlanService;
import com.usac.jobseeker.auth.application.usecase.leavecompany.LeaveCompanyService;
import com.usac.jobseeker.auth.application.usecase.listmynotices.ListMyNoticesService;
import com.usac.jobseeker.auth.application.usecase.listpendingmemberships.ListPendingMembershipsService;
import com.usac.jobseeker.auth.application.usecase.notifyaccount.NotifyAccountService;
import com.usac.jobseeker.auth.application.usecase.removebackup.RemoveBackupService;
import com.usac.jobseeker.auth.application.usecase.requestcompanymembership.RequestCompanyMembershipCommand;
import com.usac.jobseeker.auth.application.usecase.requestcompanymembership.RequestCompanyMembershipService;
import com.usac.jobseeker.auth.application.usecase.reviewcompanymembership.ReviewCompanyMembershipCommand;
import com.usac.jobseeker.auth.application.usecase.reviewcompanymembership.ReviewCompanyMembershipCommand.Decision;
import com.usac.jobseeker.auth.application.usecase.reviewcompanymembership.ReviewCompanyMembershipService;
import com.usac.jobseeker.auth.domain.model.NoticeType;
import com.usac.jobseeker.common.application.audit.AuditEntry;
import com.usac.jobseeker.common.application.outbox.OutboxEvent;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.InvalidStateException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.model.RecruiterVerification;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Empresa y respaldo (ADR-0024, BR-ACCT-12 a 17): un operador aprueba, el respaldo es un colega que
 * acepta, y quien sale deja de respaldar a otros y avisa.
 */
class CompanyAndBackupTest {

  private final InMemoryCompanies store = new InMemoryCompanies();
  private final Map<AccountId, RecruiterVerification> recruiters = new HashMap<>();
  private final List<OutboxEvent> events = new ArrayList<>();
  private final List<AuditEntry> audit = new ArrayList<>();
  private final List<String> metrics = new ArrayList<>();
  private final AccountId operator = new AccountId(UUID.randomUUID());
  private final Clock clock = Clock.fixed(Instant.parse("2026-11-29T10:00:00Z"), ZoneOffset.UTC);

  private final RecruiterVerificationReadPort verification =
      account -> Optional.ofNullable(recruiters.get(account));
  private final BackupEligibility eligibility = new BackupEligibility(store, verification);
  private final BackupLinks links = new BackupLinks(store, store);
  private final CompanyDeparture departure =
      new CompanyDeparture(store, links, events::add, UUID::randomUUID);

  private final RequestCompanyMembershipService request =
      new RequestCompanyMembershipService(
          store, verification, (u, o) -> metrics.add(u + ":" + o), clock);
  private final ReviewCompanyMembershipService review =
      new ReviewCompanyMembershipService(
          operator::equals,
          new ReviewCompanyMembershipService.Stores(store, store, departure, events::add),
          audit::add,
          (u, o) -> metrics.add(u + ":" + o),
          clock,
          UUID::randomUUID);
  private final ConfigureBackupService configure =
      new ConfigureBackupService(
          store, store, eligibility, verification, (u, o) -> metrics.add(u + ":" + o), clock);
  private final AcceptBackupService accept =
      new AcceptBackupService(store, store, eligibility, (u, o) -> metrics.add(u + ":" + o), clock);
  private final LeaveCompanyService leave =
      new LeaveCompanyService(departure, (u, o) -> metrics.add(u + ":" + o), clock);
  private final GetMyCompanyService myCompany =
      new GetMyCompanyService(store, verification, eligibility);
  private final GetSuccessionPlanService succession =
      new GetSuccessionPlanService(store, eligibility);

  private AccountId recruiter() {
    AccountId id = new AccountId(UUID.randomUUID());
    recruiters.put(id, RecruiterVerification.UNVERIFIED);
    return id;
  }

  private AccountId member(String company) {
    AccountId id = recruiter();
    request.execute(new RequestCompanyMembershipCommand(id, company));
    review.execute(new ReviewCompanyMembershipCommand(operator, id, Decision.APPROVE));
    recruiters.put(id, RecruiterVerification.VERIFIED);
    return id;
  }

  private List<OutboxEvent> left() {
    return events.stream().filter(e -> e.eventType().equals("company.member_left")).toList();
  }

  private void backup(AccountId owner, AccountId by) {
    configure.execute(new ConfigureBackupCommand(owner, by));
    accept.execute(new AcceptBackupCommand(by, owner));
  }

  // ---- pertenencia ----

  @Test
  void aRequestWaitsForTheOperatorAndNamesThatOnlyDifferInCaseAreOneCompany() {
    AccountId ana = recruiter();
    request.execute(new RequestCompanyMembershipCommand(ana, "  Acme   Talento "));

    assertThat(new ListPendingMembershipsService(operator::equals, store).execute(operator))
        .singleElement()
        .satisfies(m -> assertThat(m.companyName()).isEqualTo("Acme Talento"));
    review.execute(new ReviewCompanyMembershipCommand(operator, ana, Decision.APPROVE));
    AccountId beto = member("ACME talento");

    assertThat(store.live.get(ana).companyId()).isEqualTo(store.live.get(beto).companyId());
    assertThat(store.noticesOf(ana)).containsExactly(NoticeType.MEMBERSHIP_APPROVED);
    assertThat(audit).hasSize(2);
  }

  // BR-APPQ-12: al aprobarla, `job` pasa a la empresa las preguntas guardadas personales; rechazar
  // no avisa de nada.
  @Test
  void approvingTellsJobWhichCompanyTheAccountJoinedAndRejectingDoesNot() {
    AccountId ana = member("Acme");
    AccountId beto = recruiter();
    request.execute(new RequestCompanyMembershipCommand(beto, "Acme"));
    review.execute(new ReviewCompanyMembershipCommand(operator, beto, Decision.REJECT));

    assertThat(events)
        .singleElement()
        .satisfies(
            e -> {
              assertThat(e.eventType()).isEqualTo("company.member_joined");
              assertThat(e.aggregateId()).isEqualTo(ana.value());
              assertThat(e.payload())
                  .isEqualTo(
                      "{\"accountId\":\""
                          + ana
                          + "\",\"companyId\":\""
                          + store.live.get(ana).companyId()
                          + "\"}");
            });
  }

  @Test
  void onlyARecruiterAsksAndOnlyOneLiveRequestExists() {
    var notRecruiter =
        new RequestCompanyMembershipCommand(new AccountId(UUID.randomUUID()), "Acme");
    AccountId ana = member("Acme");
    var again = new RequestCompanyMembershipCommand(ana, "Otra");

    assertThatThrownBy(() -> request.execute(notRecruiter))
        .isInstanceOf(ForbiddenCapabilityException.class);
    assertThatThrownBy(() -> request.execute(again)).isInstanceOf(InvalidStateException.class);
    String tooLong = "x".repeat(121);
    assertThatThrownBy(() -> new RequestCompanyMembershipCommand(ana, " "))
        .isInstanceOf(ValidationFailedException.class);
    assertThatThrownBy(() -> new RequestCompanyMembershipCommand(ana, tooLong))
        .isInstanceOf(ValidationFailedException.class);
  }

  // ADR-0029: para quien no es operador la ruta no existe; nadie decide sobre sí mismo.
  @Test
  void onlyAnOperatorDecidesAndNeverAboutThemself() {
    AccountId ana = recruiter();
    request.execute(new RequestCompanyMembershipCommand(ana, "Acme"));
    var byStranger = new ReviewCompanyMembershipCommand(ana, ana, Decision.APPROVE);
    var self = new ReviewCompanyMembershipCommand(operator, operator, Decision.APPROVE);
    var nothing = new ReviewCompanyMembershipCommand(operator, recruiter(), Decision.APPROVE);
    var pending = new ListPendingMembershipsService(operator::equals, store);

    assertThatThrownBy(() -> review.execute(byStranger)).isInstanceOf(NotFoundException.class);
    assertThatThrownBy(() -> review.execute(self)).isInstanceOf(ValidationFailedException.class);
    assertThatThrownBy(() -> review.execute(nothing)).isInstanceOf(NotFoundException.class);
    assertThatThrownBy(() -> pending.execute(ana)).isInstanceOf(NotFoundException.class);
    review.execute(new ReviewCompanyMembershipCommand(operator, ana, Decision.REJECT));
    assertThat(store.live).doesNotContainKey(ana);
    assertThat(store.noticesOf(ana)).containsExactly(NoticeType.MEMBERSHIP_REJECTED);
  }

  // ---- respaldo ----

  // ADR-0029 enmienda 1: quien no está verificado no designa, ni siquiera al mismo de antes.
  @Test
  void onlyAVerifiedRecruiterDesignatesABackup() {
    AccountId ana = member("Acme");
    AccountId beto = member("Acme");
    var command = new ConfigureBackupCommand(ana, beto);

    for (var status :
        new RecruiterVerification[] {
          RecruiterVerification.UNVERIFIED, RecruiterVerification.SUSPENDED
        }) {
      recruiters.put(ana, status);
      assertThatThrownBy(() -> configure.execute(command))
          .isInstanceOf(ValidationFailedException.class)
          .hasMessageContaining("verification");
    }
    assertThat(store.backups).doesNotContainKey(ana);
  }

  @Test
  void theBackupIsAColleagueWhoHasToAccept() {
    AccountId ana = member("Acme");
    AccountId beto = member("Acme");

    configure.execute(new ConfigureBackupCommand(ana, beto));
    assertThat(store.backups.get(ana).accepted()).isFalse();
    assertThat(succession.execute(ana).backup()).isEmpty();
    assertThat(myCompany.execute(beto).backupRequests()).containsExactly(ana);
    accept.execute(new AcceptBackupCommand(beto, ana));
    accept.execute(new AcceptBackupCommand(beto, ana));

    assertThat(succession.execute(ana).backup()).contains(beto);
    assertThat(succession.canReceive(beto, store.live.get(ana).companyId())).isTrue();
    assertThat(myCompany.execute(beto).backingFor()).containsExactly(ana);
    assertThat(myCompany.execute(ana).colleagues()).containsExactly(beto);
    assertThat(store.noticesOf(beto)).contains(NoticeType.BACKUP_REQUESTED);
    assertThat(store.noticesOf(ana)).containsOnlyOnce(NoticeType.BACKUP_ACCEPTED);
    // Elegir otra vez al mismo no le pide aceptar de nuevo.
    configure.execute(new ConfigureBackupCommand(ana, beto));
    assertThat(store.backups.get(ana).accepted()).isTrue();
  }

  @Test
  void aStrangerASuspendedColleagueOrOneselfCannotBeTheBackup() {
    AccountId ana = member("Acme");
    AccountId otherCompany = member("Otra");
    AccountId suspended = member("Acme");
    recruiters.put(suspended, RecruiterVerification.SUSPENDED);

    for (AccountId candidate : List.of(ana, otherCompany, suspended, recruiter())) {
      var command = new ConfigureBackupCommand(ana, candidate);
      assertThatThrownBy(() -> configure.execute(command))
          .isInstanceOf(ValidationFailedException.class);
    }
    var noCompany = new ConfigureBackupCommand(recruiter(), ana);
    assertThatThrownBy(() -> configure.execute(noCompany))
        .isInstanceOf(InvalidStateException.class);
    var notDesignated = new AcceptBackupCommand(otherCompany, ana);
    assertThatThrownBy(() -> accept.execute(notDesignated)).isInstanceOf(NotFoundException.class);
    AccountId unknown = new AccountId(UUID.randomUUID());
    assertThatThrownBy(() -> myCompany.execute(unknown))
        .isInstanceOf(ForbiddenCapabilityException.class);
  }

  @Test
  void theOwnerRemovesTheBackup() {
    AccountId ana = member("Acme");
    backup(ana, member("Acme"));
    var remove = new RemoveBackupService(store, (u, o) -> metrics.add(u + ":" + o));

    remove.execute(ana);
    remove.execute(ana);

    assertThat(store.backups).isEmpty();
    assertThat(metrics).contains("remove_backup:removed", "remove_backup:nothing");
  }

  // ---- salir ----

  // BR-ACCT-15 a 17: quien sale deja de respaldar a otros (avisándoles) y pierde su respaldo.
  @Test
  void leavingRetiresBothSidesWarnsTheOwnersAndTellsJobWhoWasTheBackup() {
    AccountId ana = member("Acme");
    AccountId beto = member("Acme");
    AccountId carla = member("Acme");
    backup(ana, beto);
    backup(carla, beto);
    backup(beto, carla);

    leave.execute(beto);

    assertThat(store.backups).isEmpty();
    assertThat(store.noticesOf(ana)).contains(NoticeType.BACKUP_REMOVED);
    assertThat(store.noticesOf(carla)).contains(NoticeType.BACKUP_REMOVED);
    assertThat(left())
        .singleElement()
        .satisfies(
            e -> {
              assertThat(e.eventType()).isEqualTo("company.member_left");
              assertThat(e.payload()).contains("\"backupId\":\"" + carla + "\"");
            });
    assertThatThrownBy(() -> leave.execute(beto)).isInstanceOf(NotFoundException.class);
  }

  @Test
  void anOperatorRemovesAMemberAndAPendingRequestLeavesWithoutEvent() {
    AccountId ana = member("Acme");
    AccountId pending = recruiter();
    request.execute(new RequestCompanyMembershipCommand(pending, "Acme"));

    review.execute(new ReviewCompanyMembershipCommand(operator, ana, Decision.REMOVE));
    leave.execute(pending);

    assertThat(store.noticesOf(ana)).contains(NoticeType.REMOVED_FROM_COMPANY);
    assertThat(left()).hasSize(1);
    assertThat(left().get(0).payload()).doesNotContain("backupId");
    assertThat(succession.execute(ana).companyId()).isEmpty();
  }

  // ---- avisos ----

  @Test
  void noticesAreWrittenByTypeNameListedAndMarkedRead() {
    AccountId ana = recruiter();
    new NotifyAccountService(store, clock, java.time.Duration.ZERO)
        .execute(ana, "POSTINGS_RECEIVED");
    var notices = new ListMyNoticesService(store, clock);

    assertThat(notices.execute(ana))
        .extracting(NoticeStorePort.Notice::type)
        .containsExactly(NoticeType.POSTINGS_RECEIVED);
    assertThat(notices.countUnread(ana)).isOne();
    notices.markAllRead(ana);
    assertThat(store.markedRead).containsExactly(ana);
  }
}
