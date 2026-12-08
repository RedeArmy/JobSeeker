package com.usac.jobseeker.job.application.usecase;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.support.SavedQuestionsStorePort;
import com.usac.jobseeker.job.domain.model.ApplicationQuestion;
import com.usac.jobseeker.job.domain.model.SavedQuestion;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** Las bolsas de guardadas en memoria, con el mismo *compare-and-set* que el adaptador JDBC. */
final class InMemorySavedQuestions implements SavedQuestionsStorePort {

  final Map<UUID, SavedQuestion> rows = new LinkedHashMap<>();

  private static boolean in(Bank bank, SavedQuestion q) {
    return bank.company()
        ? q.companyId().filter(bank.companyId()::equals).isPresent()
        : q.companyId().isEmpty() && q.owner().equals(bank.owner());
  }

  @Override
  public List<SavedQuestion> findBank(Bank bank) {
    return rows.values().stream().filter(q -> in(bank, q)).toList();
  }

  @Override
  public Optional<SavedQuestion> find(UUID id) {
    return Optional.ofNullable(rows.get(id));
  }

  @Override
  public Set<UUID> inBank(Bank bank, Collection<UUID> ids) {
    return ids.stream()
        .filter(id -> rows.containsKey(id) && in(bank, rows.get(id)))
        .collect(Collectors.toSet());
  }

  @Override
  public boolean createWithin(Bank bank, SavedQuestion question, int limit, Instant now) {
    if (findBank(bank).size() >= limit) {
      return false;
    }
    rows.put(question.id(), question);
    return true;
  }

  @Override
  public boolean updateIfVersion(
      UUID id, long expectedVersion, ApplicationQuestion question, Instant now) {
    SavedQuestion current = rows.get(id);
    if (current == null || current.version() != expectedVersion) {
      return false;
    }
    rows.put(
        id,
        new SavedQuestion(id, current.companyId(), current.owner(), question, expectedVersion + 1));
    return true;
  }

  @Override
  public boolean deleteIfVersion(UUID id, long expectedVersion) {
    SavedQuestion current = rows.get(id);
    if (current == null || current.version() != expectedVersion) {
      return false;
    }
    rows.remove(id);
    return true;
  }

  @Override
  public int moveToCompany(AccountId owner, UUID companyId) {
    List<SavedQuestion> moving =
        rows.values().stream()
            .filter(q -> q.companyId().isEmpty() && q.owner().equals(owner))
            .toList();
    moving.forEach(
        q ->
            rows.put(
                q.id(),
                new SavedQuestion(
                    q.id(), Optional.of(companyId), q.owner(), q.question(), q.version() + 1)));
    return moving.size();
  }

  @Override
  public int deletePersonal(AccountId owner) {
    List<UUID> erased =
        rows.values().stream()
            .filter(q -> q.companyId().isEmpty() && q.owner().equals(owner))
            .map(SavedQuestion::id)
            .toList();
    erased.forEach(rows::remove);
    return erased.size();
  }
}
