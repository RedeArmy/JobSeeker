package com.usac.jobseeker.auth.application.usecase.accountdeletion;

import com.usac.jobseeker.auth.application.support.AccountDeletionStorePort;
import com.usac.jobseeker.auth.domain.model.DeletionStatus;
import com.usac.jobseeker.auth.domain.model.IdentityStatus;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** El ciclo de eliminación en memoria, con las mismas condiciones que el SQL real. */
final class InMemoryAccountDeletions implements AccountDeletionStorePort {

  /** El estado guardado de una cuenta. */
  static final class Row {
    DeletionStatus status = DeletionStatus.ACTIVE;
    Instant requestedAt;
    Instant scheduledAt;
    Instant anonymizedAt;
    IdentityStatus identity = IdentityStatus.ACTIVE;
    Instant erasedAt;
  }

  final Map<AccountId, Row> rows = new HashMap<>();

  Row add(AccountId account) {
    Row row = new Row();
    rows.put(account, row);
    return row;
  }

  @Override
  public boolean markPendingDeletion(AccountId account, Instant requestedAt, Instant scheduledAt) {
    Row row = rows.get(account);
    if (row == null || row.status != DeletionStatus.ACTIVE) {
      return false;
    }
    row.status = DeletionStatus.PENDING_DELETION;
    row.requestedAt = requestedAt;
    row.scheduledAt = scheduledAt;
    return true;
  }

  @Override
  public boolean cancelPendingDeletion(AccountId account, Instant now) {
    Row row = rows.get(account);
    if (row == null
        || row.status != DeletionStatus.PENDING_DELETION
        || !row.scheduledAt.isAfter(now)) {
      return false;
    }
    row.status = DeletionStatus.ACTIVE;
    row.requestedAt = null;
    row.scheduledAt = null;
    return true;
  }

  @Override
  public List<AccountId> findExpiredDeletions(Instant now, int limit) {
    return rows.entrySet().stream()
        .filter(e -> expired(e.getValue(), now))
        .sorted(Comparator.comparing(e -> e.getValue().scheduledAt))
        .map(Map.Entry::getKey)
        .limit(limit)
        .toList();
  }

  @Override
  public boolean markAnonymized(AccountId account, Instant now) {
    Row row = rows.get(account);
    if (row == null || !expired(row, now)) {
      return false;
    }
    row.status = DeletionStatus.ANONYMIZED;
    row.anonymizedAt = now;
    return true;
  }

  @Override
  public List<AccountId> findPendingErasures(int limit) {
    return rows.entrySet().stream()
        .filter(e -> pendingErasure(e.getValue()))
        .sorted(Comparator.comparing(e -> e.getValue().anonymizedAt))
        .map(Map.Entry::getKey)
        .limit(limit)
        .toList();
  }

  @Override
  public PendingErasures pendingErasures() {
    List<Row> pending =
        rows.values().stream().filter(InMemoryAccountDeletions::pendingErasure).toList();
    return new PendingErasures(
        pending.size(),
        pending.stream().map(r -> r.anonymizedAt).min(Comparator.naturalOrder()).orElse(null));
  }

  private static boolean pendingErasure(Row row) {
    return row.status == DeletionStatus.ANONYMIZED
        && row.erasedAt == null
        && row.identity != IdentityStatus.DELETED;
  }

  @Override
  public Optional<ErasureState> erasureState(AccountId account) {
    return Optional.ofNullable(rows.get(account))
        .map(row -> new ErasureState(row.status, row.identity, row.erasedAt));
  }

  @Override
  public void markIdentityErased(AccountId account, Instant now) {
    Row row = rows.get(account);
    if (row.erasedAt == null) {
      row.erasedAt = now;
    }
  }

  private static boolean expired(Row row, Instant now) {
    return row.status == DeletionStatus.PENDING_DELETION && !row.scheduledAt.isAfter(now);
  }
}
