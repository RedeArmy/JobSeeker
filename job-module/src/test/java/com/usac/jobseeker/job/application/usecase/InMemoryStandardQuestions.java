package com.usac.jobseeker.job.application.usecase;

import com.usac.jobseeker.job.application.support.StandardQuestionsStorePort;
import com.usac.jobseeker.job.domain.model.StandardQuestion;
import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** La bolsa estándar en memoria, con el mismo *compare-and-set* que el adaptador JDBC. */
final class InMemoryStandardQuestions implements StandardQuestionsStorePort {

  final Map<UUID, StandardQuestion> rows = new LinkedHashMap<>();

  @Override
  public List<StandardQuestion> findActive() {
    return findAll().stream().filter(StandardQuestion::active).toList();
  }

  @Override
  public List<StandardQuestion> findAll() {
    return rows.values().stream()
        .sorted(
            Comparator.comparing((StandardQuestion q) -> q.content().category())
                .thenComparing(q -> q.content().prompt()))
        .toList();
  }

  @Override
  public Optional<StandardQuestion> find(UUID id) {
    return Optional.ofNullable(rows.get(id));
  }

  @Override
  public Set<UUID> existing(Collection<UUID> ids) {
    return ids.stream().filter(rows::containsKey).collect(Collectors.toSet());
  }

  @Override
  public void create(StandardQuestion question, Instant now) {
    rows.put(question.id(), question);
  }

  @Override
  public boolean updateIfVersion(
      UUID id,
      long expectedVersion,
      StandardQuestion.Content content,
      boolean active,
      Instant now) {
    StandardQuestion current = rows.get(id);
    if (current == null || current.version() != expectedVersion) {
      return false;
    }
    rows.put(
        id,
        new StandardQuestion(
            id, current.key(), content, active, current.source(), expectedVersion + 1));
    return true;
  }
}
