package com.usac.jobseeker.ats.application.usecase.requestcandidatecontact;

import com.usac.jobseeker.common.domain.error.ContactDeniedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Clock;
import java.util.Objects;
import java.util.UUID;

/**
 * La cuota de contactos nuevos (BR-MSG-04 y 06). Se cuenta con el candado del reclutador tomado,
 * para que dos solicitudes simultáneas no pasen ambas por el último cupo.
 */
public class ContactQuota {

  private final ContactQuotaPolicy policy;
  private final RecruiterKindPort kinds;
  private final ContactAvailabilityPort availability;
  private final ContactLedgerPort ledger;
  private final Clock clock;

  public ContactQuota(
      ContactQuotaPolicy policy,
      RecruiterKindPort kinds,
      ContactAvailabilityPort availability,
      ContactLedgerPort ledger,
      Clock clock) {
    this.policy = Objects.requireNonNull(policy, "policy");
    this.kinds = Objects.requireNonNull(kinds, "kinds");
    this.availability = Objects.requireNonNull(availability, "availability");
    this.ledger = Objects.requireNonNull(ledger, "ledger");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  /** Comprueba que queda cupo; lo que devuelve se anota una vez enviada la solicitud. */
  Admission admit(AccountId recruiter, AccountId candidate) {
    ContactQuotaPolicy.Limit limit =
        kinds.isIndependent(recruiter) ? policy.independent() : policy.company();
    boolean unavailable = availability.isUnavailable(candidate, recruiter);
    if (unavailable && limit.unavailable() == 0) {
      throw new ContactDeniedException(ContactDeniedException.Reason.UNAVAILABLE_NOT_ALLOWED);
    }
    ledger.lock(recruiter);
    ContactLedgerPort.Sent sent = ledger.since(recruiter, clock.instant().minus(policy.window()));
    if (sent.total() >= limit.total()
        || (unavailable && sent.toUnavailable() >= limit.unavailable())) {
      throw new ContactDeniedException(ContactDeniedException.Reason.QUOTA_EXCEEDED);
    }
    return new Admission(unavailable);
  }

  void settle(Admission admission, UUID invitationId) {
    if (admission.unavailable()) {
      ledger.markToUnavailable(invitationId);
    }
  }

  record Admission(boolean unavailable) {}
}
