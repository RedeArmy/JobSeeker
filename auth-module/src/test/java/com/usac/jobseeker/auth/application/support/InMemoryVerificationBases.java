package com.usac.jobseeker.auth.application.support;

import com.usac.jobseeker.auth.domain.model.VerificationBasis;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Doble en memoria de la base de la verificación, con la misma semántica que el adaptador JDBC. */
public final class InMemoryVerificationBases implements VerificationBasisStorePort {

  public final Map<AccountId, VerificationBasis> bases = new HashMap<>();

  /** Los avales activos: quién avaló a quién. */
  public final List<AccountId[]> endorsements = new ArrayList<>();

  public final List<String> calls = new ArrayList<>();

  @Override
  public Optional<VerificationBasis> find(AccountId account) {
    return Optional.ofNullable(bases.get(account));
  }

  @Override
  public Map<AccountId, VerificationBasis> findAll(Collection<AccountId> accounts) {
    Map<AccountId, VerificationBasis> found = new HashMap<>(bases);
    found.keySet().retainAll(accounts);
    return found;
  }

  @Override
  public void upsert(VerificationBasis basis) {
    calls.add("upsert");
    bases.put(basis.account(), basis);
  }

  @Override
  public void remove(AccountId account, Instant now) {
    calls.add("remove");
    bases.remove(account);
    endorsements.removeIf(pair -> pair[1].equals(account));
  }

  @Override
  public void markNeedsReview(AccountId account) {
    calls.add("review");
    VerificationBasis b = bases.get(account);
    if (b != null) {
      bases.put(
          account,
          new VerificationBasis(
              b.account(),
              b.kind(),
              b.method(),
              b.companyId(),
              b.decidedBy(),
              b.endorsedBy(),
              true,
              b.verifiedAt()));
    }
  }

  @Override
  public int revokeEndorsementsGivenBy(AccountId endorser, Instant now) {
    calls.add("revoke");
    List<AccountId[]> given =
        endorsements.stream().filter(pair -> pair[0].equals(endorser)).toList();
    for (AccountId[] pair : given) {
      VerificationBasis basis = bases.get(pair[1]);
      if (basis != null) {
        bases.put(
            pair[1],
            new VerificationBasis(
                basis.account(),
                basis.kind(),
                basis.method(),
                basis.companyId(),
                basis.decidedBy(),
                basis.endorsedBy(),
                true,
                basis.verifiedAt()));
      }
    }
    endorsements.removeAll(given);
    return given.size();
  }
}
