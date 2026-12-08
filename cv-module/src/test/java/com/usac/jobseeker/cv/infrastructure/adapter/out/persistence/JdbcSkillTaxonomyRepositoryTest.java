package com.usac.jobseeker.cv.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.usecase.resolveskills.ResolveSkillsQuery;
import com.usac.jobseeker.cv.application.usecase.resolveskills.ResolveSkillsService;
import com.usac.jobseeker.cv.application.usecase.resolveskills.SkillLink;
import com.usac.jobseeker.cv.domain.model.CandidateDetails;
import com.usac.jobseeker.cv.domain.model.CandidateProfile;
import com.usac.jobseeker.cv.domain.model.CandidateProfileId;
import com.usac.jobseeker.cv.domain.model.CandidateSkill;
import com.usac.jobseeker.cv.infrastructure.CvPostgres;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * La lectura del enlace contra las tablas reales (Postgres 17): solo etiquetas que enlazan de
 * conceptos vigentes, y lo que la base exige del enlace guardado (ADR-0019, control D4).
 */
class JdbcSkillTaxonomyRepositoryTest {

  private static final Instant T0 = Instant.parse("2026-12-08T10:00:00Z");

  private final JdbcClient jdbc = JdbcClient.create(CvPostgres.dataSource());
  private final JdbcSkillTaxonomyRepository taxonomy = new JdbcSkillTaxonomyRepository(jdbc);
  // Cada prueba usa sus propias etiquetas: la base es compartida.
  private final String tag = UUID.randomUUID().toString().substring(0, 8);

  private UUID concept(String status) {
    UUID id = UUID.randomUUID();
    jdbc.sql(
            "insert into skills (id, esco_uri, source, status, updated_at)"
                + " values (:id, :uri, 'ESCO', :status, :at)")
        .param("id", id)
        .param("uri", "http://data.europa.eu/esco/skill/" + id)
        .param("status", status)
        .param("at", java.sql.Timestamp.from(T0))
        .update();
    return id;
  }

  private void label(UUID skill, String label, String kind) {
    jdbc.sql(
            "insert into skill_labels (skill_id, language, label, label_norm, kind)"
                + " values (:skill, 'es', :label, :norm, :kind)")
        .param("skill", skill)
        .param("label", label)
        .param("norm", com.usac.jobseeker.common.domain.rules.SkillNames.key(label))
        .param("kind", kind)
        .update();
  }

  private String key(String label) {
    return com.usac.jobseeker.common.domain.rules.SkillNames.key(label);
  }

  @Test
  void onlyLinkableLabelsOfActiveConceptsAreFound() {
    UUID unique = concept("ACTIVE");
    label(unique, "Única " + tag, "PREFERRED");
    label(unique, "Sinónimo " + tag, "ALTERNATIVE");
    UUID first = concept("ACTIVE");
    UUID second = concept("ACTIVE");
    label(first, "Compartida " + tag, "ALTERNATIVE");
    label(second, "Compartida " + tag, "PREFERRED");
    UUID hidden = concept("ACTIVE");
    label(hidden, "Oculta " + tag, "HIDDEN");
    UUID retired = concept("OBSOLETE");
    label(retired, "Retirada " + tag, "PREFERRED");

    var found =
        taxonomy.linkableConcepts(
            List.of(
                key("Única " + tag),
                key("Sinónimo " + tag),
                key("Compartida " + tag),
                key("Oculta " + tag),
                key("Retirada " + tag)));

    assertThat(found)
        .containsEntry(key("Única " + tag), java.util.Set.of(unique))
        .containsEntry(key("Sinónimo " + tag), java.util.Set.of(unique))
        .containsEntry(key("Compartida " + tag), java.util.Set.of(first, second))
        .doesNotContainKeys(key("Oculta " + tag), key("Retirada " + tag));
    assertThat(taxonomy.linkableConcepts(List.of())).isEmpty();
  }

  // Control D4, con la consulta real: lo ambiguo, lo oculto y lo bloqueado no enlazan.
  @Test
  void anAmbiguousHiddenOrBlockedLabelNeverLinksThroughTheUseCase() {
    UUID unique = concept("ACTIVE");
    label(unique, "Única " + tag, "PREFERRED");
    UUID first = concept("ACTIVE");
    UUID second = concept("ACTIVE");
    label(first, "Compartida " + tag, "PREFERRED");
    label(second, "Compartida " + tag, "PREFERRED");
    UUID hidden = concept("ACTIVE");
    label(hidden, "Oculta " + tag, "HIDDEN");
    UUID blockedConcept = concept("ACTIVE");
    label(blockedConcept, "Bloqueada " + tag, "PREFERRED");
    jdbc.sql("insert into skill_link_blocklist (label_norm, reason) values (:k, 'prueba')")
        .param("k", key("Bloqueada " + tag))
        .update();
    var service =
        new ResolveSkillsService(
            new JdbcSkillTaxonomyRepository(jdbc) {
              @Override
              public Optional<String> currentVersion() {
                return Optional.of("v1.2.1");
              }
            },
            (useCase, outcome) -> {});

    var links =
        service.execute(
            new ResolveSkillsQuery(
                List.of("Única " + tag, "Compartida " + tag, "Oculta " + tag, "Bloqueada " + tag)));

    assertThat(links)
        .containsExactly(
            Map.entry("Única " + tag, new SkillLink(unique, SkillLink.EXACT_LABEL, "v1.2.1")));
    assertThat(taxonomy.blocked(List.of(key("Bloqueada " + tag), key("Única " + tag))))
        .containsExactly(key("Bloqueada " + tag));
    assertThat(taxonomy.blocked(List.of())).isEmpty();
  }

  @Test
  void aCandidateSkillKeepsItsTextAndStoresTheLinkBesideIt() {
    UUID java = concept("ACTIVE");
    var sets = new JdbcCandidateCollectionsRepository(jdbc);
    var profile = profile();

    sets.replaceSkills(
        profile,
        List.of(new CandidateSkill("JAVA 17", 3), new CandidateSkill("Cobol", null)),
        Map.of("JAVA 17", new SkillLink(java, SkillLink.EXACT_LABEL, "v1.2.1")));

    var rows =
        jdbc.sql(
                "select raw_name, skill_id, skill_link_method, skill_taxonomy_version"
                    + " from candidate_skills where candidate_profile_id = :p order by raw_name")
            .param("p", profile.value())
            .query(
                (r, n) ->
                    List.of(
                        String.valueOf(r.getString(1)),
                        String.valueOf(r.getObject(2)),
                        String.valueOf(r.getString(3)),
                        String.valueOf(r.getString(4))))
            .list();
    assertThat(rows)
        .containsExactly(
            List.of("Cobol", "null", "null", "null"),
            List.of("JAVA 17", java.toString(), "EXACT_LABEL", "v1.2.1"));
    assertThat(sets.findByProfileId(profile).skills())
        .containsExactly(new CandidateSkill("Cobol", null), new CandidateSkill("JAVA 17", 3));
  }

  @Test
  void theDatabaseRejectsALinkWithoutItsVersionOrToAMissingConcept() {
    var profile = profile();
    var sets = new JdbcCandidateCollectionsRepository(jdbc);
    var skills = List.of(new CandidateSkill("Java", null));
    var missing = Map.of("Java", new SkillLink(UUID.randomUUID(), SkillLink.EXACT_LABEL, "v1.2.1"));

    assertThatThrownBy(() -> sets.replaceSkills(profile, skills, missing))
        .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    // Sin transacción, el reemplazo fallido ya borró la fila anterior: se escribe otra sin enlace.
    sets.replaceSkills(profile, skills);
    assertThatThrownBy(
            () ->
                jdbc.sql(
                        "update candidate_skills set skill_id = :s where candidate_profile_id = :p")
                    .param("s", concept("ACTIVE"))
                    .param("p", profile.value())
                    .update())
        .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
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
                "tax@example.test", null, null, null, null, null, null, null, null, null),
            T0);
    new JdbcCandidateProfileRepository(jdbc).insertIfAbsent(profile);
    return profile.id();
  }
}
