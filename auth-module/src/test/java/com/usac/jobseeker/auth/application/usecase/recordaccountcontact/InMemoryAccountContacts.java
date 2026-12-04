package com.usac.jobseeker.auth.application.usecase.recordaccountcontact;

import com.usac.jobseeker.auth.application.support.AccountContactStorePort;
import com.usac.jobseeker.auth.domain.model.ContactEmail;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/** La misma regla que el adaptador JDBC («gana la fuente más reciente»), sin base de datos. */
public final class InMemoryAccountContacts implements AccountContactStorePort {

  private final Map<AccountId, Contact> rows = new HashMap<>();

  @Override
  public boolean saveIfNewer(
      AccountId account, ContactEmail email, boolean verified, Instant occurredAt) {
    Contact current = rows.get(account);
    if (current != null && !current.sourceOccurredAt().isBefore(occurredAt)) {
      return false;
    }
    rows.put(account, new Contact(email, verified, occurredAt));
    return true;
  }

  @Override
  public Optional<Contact> find(AccountId account) {
    return Optional.ofNullable(rows.get(account));
  }
}
