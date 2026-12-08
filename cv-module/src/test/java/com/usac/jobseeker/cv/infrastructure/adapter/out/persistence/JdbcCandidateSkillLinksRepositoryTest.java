package com.usac.jobseeker.cv.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.usecase.relinkcandidateskills.CandidateSkillLinksPort.Relink;
import com.usac.jobseeker.cv.application.usecase.relinkcandidateskills.RelinkCandidateSkillsCommand;
import com.usac.jobseeker.cv.application.usecase.relinkcandidateskills.RelinkCandidateSkillsService;
import com.usac.jobseeker.cv.application.usecase.relinkcandidateskills.RelinkedBatch;
import com.usac.jobseeker.cv.application.usecase.resolveskills.SkillLink;
import com.usac.jobseeker.cv.domain.model.CandidateDetails;
import com.usac.jobseeker.cv.domain.model.CandidateProfile;
import com.usac.jobseeker.cv.domain.model.CandidateProfileId;
import com.usac.jobseeker.cv.domain.model.CandidateSkill;
import com.usac.jobseeker.cv.infrastructure.CvPostgres;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * El re-enlace por tandas de `candidate_skills` contra la tabla real (`tdd/cv-module.md` §10.9).
 */
class JdbcCandidateSkillLinksRepositoryTest {

  private static final Instant T0 = Instant.parse("2026-12-08T10:00:00Z");

  private final JdbcClient jdbc = JdbcClient.create(CvPostgres.dataSource());
  private final JdbcCandidateSkillLinksRepository links =
      new JdbcCandidateSkillLinksRepository(jdbc);
  private final JdbcCandidateCollectionsRepository sets =
      new JdbcCandidateCollectionsRepository(jdbc);
  private final String java = "Java " + UUID.randomUUID().toString().substring(0, 8);

  private UUID concept() {
    UUID id = UUID.randomUUID();
    jdbc.sql(
            "insert into skills (id, esco_uri, source, status, updated_at)"
                + " values (:id, :uri, 'ESCO', 'ACTIVE', :at)")
        .param("id", id)
        .param("uri", "http://data.europa.eu/esco/skill/" + id)
        .param("at", Timestamp.from(T0))
        .update();
    return id;
  }

  private CandidateProfileId profile() {
    AccountId account = new AccountId(UUID.randomUUID());
    jdbc.sql("insert into accounts (id, is_candidate_enabled) values (:id, true)")
        .param("id", account.value())
        .update();
    var profile =
        CandidateProfile.create(
            new CandidateProfileId(UUID.randomUUID()),
            account,
            CandidateDetails.of(
                "rl@example.test", null, null, null, null, null, null, null, null, null),
            T0);
    new JdbcCandidateProfileRepository(jdbc).insertIfAbsent(profile);
    return profile.id();
  }

  private String linkOf(CandidateProfileId profile, String name) {
    return jdbc.sql(
            "select coalesce(cast(skill_id as text), '-') || '/' || coalesce(skill_taxonomy_version, '-')"
                + " from candidate_skills where candidate_profile_id = :p and raw_name = :n")
        .param("p", profile.value())
        .param("n", name)
        .query(String.class)
        .single();
  }

  // Recorre todo por tandas; repetirlo no escribe nada y una versión que ya no enlaza lo quita.
  @Test
  void relinkingWalksEveryBatchAndIsIdempotent() {
    UUID concept = concept();
    CandidateProfileId profile = profile();
    sets.replaceSkills(
        profile, List.of(new CandidateSkill(java, 2), new CandidateSkill("Cobol", null)));
    Map<String, SkillLink> catalog =
        new HashMap<>(Map.of(java, new SkillLink(concept, SkillLink.EXACT_LABEL, "v1.2.1")));
    var service =
        new RelinkCandidateSkillsService(
            links,
            query -> {
              Map<String, SkillLink> found = new HashMap<>();
              query
                  .names()
                  .forEach(
                      n -> {
                        if (catalog.containsKey(n)) found.put(n, catalog.get(n));
                      });
              return found;
            },
            (u, o) -> {});

    walk(service);
    assertThat(linkOf(profile, java)).isEqualTo(concept + "/v1.2.1");
    assertThat(linkOf(profile, "Cobol")).isEqualTo("-/-");
    assertThat(walk(service).stream().mapToInt(RelinkedBatch::changed).sum()).isZero();

    catalog.clear();
    walk(service);
    assertThat(linkOf(profile, java)).isEqualTo("-/-");
  }

  @Test
  void aSkillRenamedMeanwhileIsLeftAlone() {
    CandidateProfileId profile = profile();
    sets.replaceSkills(profile, List.of(new CandidateSkill(java, null)));
    UUID row =
        jdbc.sql("select id from candidate_skills where candidate_profile_id = :p")
            .param("p", profile.value())
            .query(UUID.class)
            .single();

    assertThat(
            links.relink(
                List.of(
                    new Relink(
                        row, "otro", new SkillLink(concept(), SkillLink.EXACT_LABEL, "v1")))))
        .isZero();
    assertThat(links.relink(List.of())).isZero();
  }

  private static List<RelinkedBatch> walk(RelinkCandidateSkillsService service) {
    List<RelinkedBatch> batches = new ArrayList<>();
    UUID after = null;
    RelinkedBatch batch;
    do {
      batch = service.execute(new RelinkCandidateSkillsCommand(after, 3));
      batches.add(batch);
      after = batch.last();
    } while (batch.scanned() == 3);
    return batches;
  }
}
