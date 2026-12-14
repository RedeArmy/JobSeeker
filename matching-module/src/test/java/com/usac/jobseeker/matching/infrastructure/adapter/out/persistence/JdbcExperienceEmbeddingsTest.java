package com.usac.jobseeker.matching.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.matching.domain.model.CandidateProfileId;
import com.usac.jobseeker.matching.domain.model.EmbeddingVector;
import com.usac.jobseeker.matching.domain.model.EntityEmbedding;
import com.usac.jobseeker.matching.domain.model.ExperienceAffinities;
import com.usac.jobseeker.matching.domain.model.JobPostingId;
import com.usac.jobseeker.matching.infrastructure.MatchingPostgres;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Los vectores de cada experiencia y su coseno con la vacante contra PostgreSQL 17 (TD-038, §15):
 * solo con el mismo modelo, en lote, y nada queda al anonimizar (BR-DATA-05).
 */
class JdbcExperienceEmbeddingsTest {

  private static final int DIMENSIONS = 1024;
  private static final String MODEL = "qwen3-embedding:0.6b";
  private static final Instant NOW = Instant.parse("2026-12-04T10:00:00Z");
  private static final String A = "a".repeat(64);
  private static final String B = "b".repeat(64);

  private final JdbcClient jdbc = JdbcClient.create(MatchingPostgres.dataSource());
  private final JdbcEmbeddingRepository repository =
      new JdbcEmbeddingRepository(jdbc, MatchingPostgres.transactions());

  private static EmbeddingVector vector(float... head) {
    float[] values = new float[DIMENSIONS];
    System.arraycopy(head, 0, values, 0, head.length);
    return EmbeddingVector.of(values);
  }

  private JobPostingId job(String model, float... head) {
    JobPostingId id = new JobPostingId(UUID.randomUUID());
    repository.saveJobEmbedding(
        id, true, new EntityEmbedding(vector(head), model, "c".repeat(64), false, NOW));
    return id;
  }

  private CandidateProfileId profile(AccountId account) {
    CandidateProfileId id = new CandidateProfileId(UUID.randomUUID());
    repository.registerProfile(account, id);
    return id;
  }

  @Test
  void experiencesAreSavedReadAndOnlyTheCurrentOnesAreKept() {
    CandidateProfileId id = profile(new AccountId(UUID.randomUUID()));

    assertThat(repository.saveExperienceEmbedding(id, A, vector(1, 0), MODEL, NOW)).isTrue();
    assertThat(repository.saveExperienceEmbedding(id, B, vector(0, 1), MODEL, NOW)).isTrue();
    assertThat(repository.saveExperienceEmbedding(id, B, vector(0, 1), "otro", NOW)).isTrue();
    assertThat(repository.findExperienceModels(id))
        .containsEntry(A, MODEL)
        .containsEntry(B, "otro");

    assertThat(repository.retainExperiences(id, Set.of(A))).isOne();
    assertThat(repository.findExperienceModels(id)).containsOnlyKeys(A);
    assertThat(repository.retainExperiences(id, Set.of())).isOne();
    assertThat(repository.findExperienceModels(id)).isEmpty();
  }

  @Test
  void theAffinityIsTheCosineWithTheJobAndOnlyWithTheSameModel() {
    CandidateProfileId id = profile(new AccountId(UUID.randomUUID()));
    repository.saveExperienceEmbedding(id, A, vector(1, 0), MODEL, NOW);
    repository.saveExperienceEmbedding(id, B, vector(0.6f, 0.8f), MODEL, NOW);
    JobPostingId same = job(MODEL, 1, 0);
    JobPostingId other = job("otro", 1, 0);
    JobPostingId noVector = new JobPostingId(UUID.randomUUID());

    ExperienceAffinities pair = repository.forPair(id, same);
    assertThat(pair.of(A)).hasValueSatisfying(c -> assertThat(c).isCloseTo(1.0, within(1e-6)));
    assertThat(pair.of(B)).hasValueSatisfying(c -> assertThat(c).isCloseTo(0.6, within(1e-6)));
    // Entre sí, para saber si son el mismo rol (ADR-0035 D53): solo con el mismo modelo.
    assertThat(pair.between(B, A))
        .hasValueSatisfying(c -> assertThat(c).isCloseTo(0.6, within(1e-6)));
    assertThat(repository.forProfile(id, List.of(same))).containsEntry(same, pair);
    assertThat(repository.forPair(id, other)).isEqualTo(ExperienceAffinities.NONE);

    assertThat(repository.forProfile(id, List.of(same, other, noVector))).containsOnlyKeys(same);
    CandidateProfileId withoutExperiences = profile(new AccountId(UUID.randomUUID()));
    assertThat(repository.forJob(same, List.of(id, withoutExperiences))).containsOnlyKeys(id);
    assertThat(repository.forJob(same, List.of())).isEmpty();
  }

  @Test
  void anonymizingDeletesTheExperiencesAndALateWriteLeavesNothing() {
    AccountId account = new AccountId(UUID.randomUUID());
    CandidateProfileId id = profile(account);
    repository.saveExperienceEmbedding(id, A, vector(1, 0), MODEL, NOW);

    repository.anonymizeProfile(account);

    assertThat(repository.findExperienceModels(id)).isEmpty();
    assertThat(repository.saveExperienceEmbedding(id, B, vector(1, 0), MODEL, NOW)).isFalse();
    assertThat(repository.findExperienceModels(id)).isEmpty();
  }
}
