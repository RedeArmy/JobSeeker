package com.usac.jobseeker.job.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.support.RequirementSkillLink;
import com.usac.jobseeker.job.application.usecase.relinkjobrequirements.RelinkJobRequirementsCommand;
import com.usac.jobseeker.job.application.usecase.relinkjobrequirements.RelinkJobRequirementsService;
import com.usac.jobseeker.job.application.usecase.relinkjobrequirements.RelinkedRequirements;
import com.usac.jobseeker.job.domain.model.JobDetails;
import com.usac.jobseeker.job.domain.model.JobPosting;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import com.usac.jobseeker.job.domain.model.JobRequirement;
import com.usac.jobseeker.job.domain.model.RequirementType;
import com.usac.jobseeker.job.infrastructure.JobPostgres;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * El enlace de los requisitos a la taxonomía contra la tabla real (ADR-0019, `tdd/job-module.md`
 * §10.8).
 */
class JdbcRequirementSkillLinksTest {

  private static final Instant T0 = Instant.parse("2026-12-08T10:00:00Z");

  private final JdbcClient jdbc = JdbcClient.create(JobPostgres.dataSource());
  private final JdbcJobPostingRepository postings = new JdbcJobPostingRepository(jdbc);
  private final JdbcJobRequirementsRepository requirements =
      new JdbcJobRequirementsRepository(jdbc);
  private final String java = "Java " + UUID.randomUUID().toString().substring(0, 8);
  private final UUID concept = UUID.randomUUID();

  private JobPostingId posting() {
    AccountId owner = new AccountId(UUID.randomUUID());
    jdbc.sql("insert into accounts (id, is_recruiter_enabled) values (:id, true)")
        .param("id", owner.value())
        .update();
    JobPosting posting =
        JobPosting.create(
            new JobPostingId(UUID.randomUUID()),
            owner,
            JobDetails.of("Backend", "d", null, null, null, null, null, null),
            T0);
    postings.insert(posting);
    return posting.id();
  }

  private List<JobRequirement> sample() {
    return List.of(
        new JobRequirement(RequirementType.SKILL, true, java, 3, null, null, null, null),
        new JobRequirement(RequirementType.SKILL, false, "Cobol", null, null, null, null, null),
        new JobRequirement(
            RequirementType.EXPERIENCE_YEARS, true, null, null, null, 2, null, null));
  }

  private List<List<String>> links(JobPostingId id) {
    return jdbc.sql(
            "select coalesce(skill_name, '-'), coalesce(cast(skill_id as text), '-'),"
                + " coalesce(skill_link_method, '-'), coalesce(skill_taxonomy_version, '-')"
                + " from job_requirements where job_posting_id = :p order by position")
        .param("p", id.value())
        .query((r, n) -> List.of(r.getString(1), r.getString(2), r.getString(3), r.getString(4)))
        .list();
  }

  // El enlace va al lado del nombre, que no cambia; solo un requisito de habilidad puede llevarlo.
  @Test
  void replacingStoresTheLinkBesideTheWrittenName() {
    JobPostingId id = posting();

    requirements.replace(
        id, sample(), Map.of(java, new RequirementSkillLink(concept, "EXACT_LABEL", "v1.2.1")));

    assertThat(links(id))
        .containsExactly(
            List.of(java, concept.toString(), "EXACT_LABEL", "v1.2.1"),
            List.of("Cobol", "-", "-", "-"),
            List.of("-", "-", "-", "-"));
    assertThat(requirements.findByPosting(id)).containsExactlyElementsOf(sample());
  }

  // Re-enlazar recorre todo por tandas, no avanza la versión de la vacante y repetirlo no escribe.
  @Test
  void relinkingWalksEveryBatchAndIsIdempotent() {
    JobPostingId id = posting();
    requirements.replace(id, sample());
    long version = postings.findById(id).orElseThrow().version();
    Map<String, RequirementSkillLink> catalog =
        new HashMap<>(Map.of(java, new RequirementSkillLink(concept, "EXACT_LABEL", "v1.2.1")));
    var service =
        new RelinkJobRequirementsService(
            requirements,
            names -> {
              Map<String, RequirementSkillLink> found = new HashMap<>();
              names.forEach(
                  n -> {
                    if (catalog.containsKey(n)) found.put(n, catalog.get(n));
                  });
              return found;
            },
            (u, o) -> {});

    walk(service);
    assertThat(links(id).getFirst())
        .containsExactly(java, concept.toString(), "EXACT_LABEL", "v1.2.1");
    assertThat(walk(service).stream().mapToInt(RelinkedRequirements::changed).sum()).isZero();

    // Una versión nueva que ya no lo enlaza (ambiguo, por ejemplo) lo deja sin enlace.
    catalog.clear();
    walk(service);
    assertThat(links(id).getFirst()).containsExactly(java, "-", "-", "-");
    assertThat(postings.findById(id).orElseThrow().version()).isEqualTo(version);
  }

  // Un requisito cuyo nombre cambió entre la lectura y la escritura no se toca.
  @Test
  void aRequirementRenamedMeanwhileIsLeftAlone() {
    JobPostingId id = posting();
    requirements.replace(id, sample());
    UUID first =
        jdbc.sql("select id from job_requirements where job_posting_id = :p and position = 0")
            .param("p", id.value())
            .query(UUID.class)
            .single();

    int changed =
        requirements.relink(
            List.of(
                new com.usac.jobseeker.job.application.usecase.relinkjobrequirements
                    .RequirementSkillLinksPort.Relink(
                    first, "otro nombre", new RequirementSkillLink(concept, "EXACT_LABEL", "v1"))));

    assertThat(changed).isZero();
    assertThat(requirements.relink(List.of())).isZero();
  }

  private static List<RelinkedRequirements> walk(RelinkJobRequirementsService service) {
    List<RelinkedRequirements> batches = new ArrayList<>();
    UUID after = null;
    RelinkedRequirements batch;
    do {
      batch = service.execute(new RelinkJobRequirementsCommand(after, 2));
      batches.add(batch);
      after = batch.last();
    } while (batch.scanned() == 2);
    return batches;
  }
}
