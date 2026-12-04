package com.usac.jobseeker.auth.application.usecase.company;

import com.usac.jobseeker.auth.application.support.CompanyStorePort;
import com.usac.jobseeker.auth.application.support.NoticeStorePort;
import com.usac.jobseeker.auth.domain.model.CompanyMembership;
import com.usac.jobseeker.auth.domain.model.NoticeType;
import com.usac.jobseeker.auth.domain.model.RecruiterBackup;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Empresas, respaldos y avisos en memoria, con las mismas condiciones que el SQL real. */
public final class InMemoryCompanies implements CompanyStorePort, NoticeStorePort {

  public final Map<AccountId, CompanyMembership> live = new LinkedHashMap<>();
  public final Map<String, UUID> companies = new HashMap<>();
  public final Map<AccountId, RecruiterBackup> backups = new LinkedHashMap<>();
  public final Map<AccountId, List<NoticeType>> notices = new HashMap<>();
  public final List<AccountId> markedRead = new ArrayList<>();

  public List<NoticeType> noticesOf(AccountId account) {
    return notices.getOrDefault(account, List.of());
  }

  @Override
  public Optional<CompanyMembership> liveMembership(AccountId account) {
    return Optional.ofNullable(live.get(account));
  }

  @Override
  public boolean requestMembership(AccountId account, String companyName, Instant now) {
    return live.putIfAbsent(
            account,
            new CompanyMembership(
                account, null, companyName, CompanyMembership.Status.PENDING, now))
        == null;
  }

  @Override
  public List<CompanyMembership> pendingRequests(int limit) {
    return live.values().stream()
        .filter(m -> m.status() == CompanyMembership.Status.PENDING)
        .limit(limit)
        .toList();
  }

  @Override
  public Optional<CompanyMembership> approve(AccountId account, Instant now) {
    CompanyMembership pending = live.get(account);
    if (pending == null || pending.isActive()) {
      return Optional.empty();
    }
    UUID company =
        companies.computeIfAbsent(
            pending.companyName().toLowerCase(Locale.ROOT), k -> UUID.randomUUID());
    live.put(
        account,
        new CompanyMembership(
            account,
            company,
            pending.companyName(),
            CompanyMembership.Status.ACTIVE,
            pending.requestedAt()));
    return liveMembership(account);
  }

  @Override
  public boolean reject(AccountId account, Instant now) {
    CompanyMembership pending = live.get(account);
    if (pending == null || pending.isActive()) {
      return false;
    }
    live.remove(account);
    return true;
  }

  @Override
  public boolean end(AccountId account, Instant now) {
    return live.remove(account) != null;
  }

  @Override
  public List<AccountId> activeMembers(UUID companyId) {
    return live.values().stream()
        .filter(m -> m.isActive() && companyId.equals(m.companyId()))
        .map(CompanyMembership::account)
        .toList();
  }

  @Override
  public Optional<RecruiterBackup> backupOf(AccountId owner) {
    return Optional.ofNullable(backups.get(owner));
  }

  @Override
  public List<RecruiterBackup> backing(AccountId backup) {
    return backups.values().stream().filter(b -> b.backup().equals(backup)).toList();
  }

  @Override
  public void saveBackup(AccountId owner, AccountId backup, UUID companyId, Instant now) {
    backups.put(owner, new RecruiterBackup(owner, backup, companyId, false));
  }

  @Override
  public boolean acceptBackup(AccountId owner, AccountId backup, Instant now) {
    RecruiterBackup link = backups.get(owner);
    if (link == null || !link.backup().equals(backup) || link.accepted()) {
      return false;
    }
    backups.put(owner, new RecruiterBackup(owner, backup, link.companyId(), true));
    return true;
  }

  @Override
  public boolean removeBackup(AccountId owner) {
    return backups.remove(owner) != null;
  }

  @Override
  public void add(AccountId account, NoticeType type, Instant at) {
    notices.computeIfAbsent(account, k -> new ArrayList<>()).add(type);
  }

  @Override
  public boolean hasUnreadSince(AccountId account, NoticeType type, Instant since) {
    return !markedRead.contains(account) && noticesOf(account).contains(type);
  }

  @Override
  public List<Notice> latest(AccountId account, int limit) {
    return noticesOf(account).stream()
        .limit(limit)
        .map(t -> new Notice(t, Instant.EPOCH, false))
        .toList();
  }

  @Override
  public long countUnread(AccountId account) {
    return noticesOf(account).size();
  }

  @Override
  public void markAllRead(AccountId account, Instant at) {
    markedRead.add(account);
  }
}
