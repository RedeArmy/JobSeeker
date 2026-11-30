package com.usac.jobseeker.ats.application.support;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Los candidatos que un reclutador puede volver a invitar (BR-VIS-09 y 11): los que postularon a
 * sus procesos anteriores y hoy se dejan contactar. Lo usan el listado y la invitación, para que no
 * puedan discrepar.
 */
public class PastCandidates {

  // Un reclutador de un piloto no llega; si llega, se pagina.
  private static final int LIMIT = 200;

  private final InvitationStorePort store;
  private final RecontactScopePort scope;
  private final ContactableCandidatesPort contactable;

  public PastCandidates(
      InvitationStorePort store, RecontactScopePort scope, ContactableCandidatesPort contactable) {
    this.store = Objects.requireNonNull(store, "store");
    this.scope = Objects.requireNonNull(scope, "scope");
    this.contactable = Objects.requireNonNull(contactable, "contactable");
  }

  public Map<AccountId, ContactableCandidatesPort.Candidate> of(AccountId recruiter) {
    var former = scope.formerPostings(recruiter);
    if (former.isEmpty()) {
      return Map.of();
    }
    // BR-ACCT-05: nunca uno mismo.
    List<AccountId> applicants =
        store.applicantsOf(former, LIMIT).stream().filter(a -> !a.equals(recruiter)).toList();
    return applicants.isEmpty() ? Map.of() : contactable.contactable(recruiter, applicants);
  }
}
