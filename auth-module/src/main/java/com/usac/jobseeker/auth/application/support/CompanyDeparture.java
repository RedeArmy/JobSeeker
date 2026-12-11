package com.usac.jobseeker.auth.application.support;

import static com.usac.jobseeker.common.application.outbox.OutboxEvent.FIRST_EVENT_VERSION;

import com.usac.jobseeker.auth.domain.event.CompanyMemberLeft;
import com.usac.jobseeker.auth.domain.model.CompanyMembership;
import com.usac.jobseeker.auth.domain.model.RecruiterBackup;
import com.usac.jobseeker.common.application.outbox.DomainEventPublisherPort;
import com.usac.jobseeker.common.application.outbox.OutboxEvent;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.slf4j.MDC;

/**
 * La salida de una empresa, igual la declare el titular o la haga un operador (BR-ACCT-14, 15 y
 * 17): termina la pertenencia, retira el respaldo propio y las veces que respaldaba a otros, y
 * publica `company.member_left` con quién era el respaldo aceptado para que `job` traspase.
 */
public class CompanyDeparture {

  private final CompanyStorePort companies;
  private final BackupLinks links;
  private final DomainEventPublisherPort events;
  private final Supplier<UUID> ids;
  private final VerificationOnDeparture verification;

  public CompanyDeparture(
      CompanyStorePort companies,
      BackupLinks links,
      DomainEventPublisherPort events,
      Supplier<UUID> ids) {
    this(companies, links, events, ids, VerificationOnDeparture.NONE);
  }

  public CompanyDeparture(
      CompanyStorePort companies,
      BackupLinks links,
      DomainEventPublisherPort events,
      Supplier<UUID> ids,
      VerificationOnDeparture verification) {
    this.companies = Objects.requireNonNull(companies, "companies");
    this.links = Objects.requireNonNull(links, "links");
    this.events = Objects.requireNonNull(events, "events");
    this.ids = Objects.requireNonNull(ids, "ids");
    this.verification = Objects.requireNonNull(verification, "verification");
  }

  /** `false` si la cuenta no tenía solicitud ni pertenencia viva. */
  public boolean leave(AccountId account, Instant now) {
    Optional<CompanyMembership> membership = companies.liveMembership(account);
    if (membership.isEmpty() || !companies.end(account, now)) {
      return false;
    }
    Optional<AccountId> backup =
        companies.backupOf(account).filter(RecruiterBackup::accepted).map(RecruiterBackup::backup);
    companies.removeBackup(account);
    links.retireAsBackup(account, now);
    // Una solicitud sin aprobar no tenía empresa ni vacantes que traspasar.
    if (membership.get().isActive()) {
      verification.apply(account, membership.get().companyId(), now);
      events.publish(
          new OutboxEvent(
              ids.get(),
              CompanyMemberLeft.AGGREGATE_TYPE,
              account.value(),
              now.toEpochMilli(),
              CompanyMemberLeft.EVENT_TYPE,
              FIRST_EVENT_VERSION,
              CompanyMemberLeft.payload(account, membership.get().companyId(), backup),
              MDC.get("traceId")));
    }
    return true;
  }
}
