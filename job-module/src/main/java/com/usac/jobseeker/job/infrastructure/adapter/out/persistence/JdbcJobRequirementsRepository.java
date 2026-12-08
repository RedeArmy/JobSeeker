package com.usac.jobseeker.job.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.job.application.support.JobRequirementsStorePort;
import com.usac.jobseeker.job.application.support.RequirementSkillLink;
import com.usac.jobseeker.job.application.usecase.relinkjobrequirements.RequirementSkillLinksPort;
import com.usac.jobseeker.job.domain.model.EducationLevel;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import com.usac.jobseeker.job.domain.model.JobRequirement;
import com.usac.jobseeker.job.domain.model.LanguageProficiency;
import com.usac.jobseeker.job.domain.model.RequirementType;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Adaptador JDBC de `job_requirements`. El conjunto se reemplaza completo (borrar y volver a
 * insertar) dentro de la transacción del caso de uso, que ya avanzó la versión de la vacante: nunca
 * se edita un requisito suelto, así que el orden y las restricciones únicas se resuelven con un
 * solo patrón.
 */
public class JdbcJobRequirementsRepository
    implements JobRequirementsStorePort, RequirementSkillLinksPort {

  private static final String POSTING = "posting";

  private final JdbcClient jdbc;

  public JdbcJobRequirementsRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public List<JobRequirement> findByPosting(JobPostingId id) {
    return jdbc.sql(
            "select requirement_type, is_mandatory, skill_name, min_level, education_level,"
                + " min_years, language, min_proficiency from job_requirements"
                + " where job_posting_id = :posting order by position")
        .param(POSTING, id.value())
        .query((rows, n) -> requirementOf(rows))
        .list();
  }

  @Override
  public Map<JobPostingId, List<JobRequirement>> findByPostings(Collection<JobPostingId> ids) {
    Map<JobPostingId, List<JobRequirement>> found = new HashMap<>();
    if (ids.isEmpty()) {
      return found;
    }
    jdbc.sql(
            "select job_posting_id, requirement_type, is_mandatory, skill_name, min_level,"
                + " education_level, min_years, language, min_proficiency from job_requirements"
                + " where job_posting_id = any(:ids) order by job_posting_id, position")
        .param("ids", ids.stream().map(JobPostingId::value).toArray(UUID[]::new))
        .query(
            (ResultSet rows) -> {
              found
                  .computeIfAbsent(
                      new JobPostingId(rows.getObject("job_posting_id", UUID.class)),
                      key -> new ArrayList<>())
                  .add(requirementOf(rows));
            });
    return found;
  }

  @Override
  public void replace(
      JobPostingId id, List<JobRequirement> requirements, Map<String, RequirementSkillLink> links) {
    jdbc.sql("delete from job_requirements where job_posting_id = :posting")
        .param(POSTING, id.value())
        .update();
    if (requirements.isEmpty()) {
      return;
    }
    // TD-047: una sola sentencia para todo el conjunto, como `cv` (TD-R11), en lugar de una por
    // requisito. La posición sale del orden de los arreglos (`with ordinality`, que empieza en 1).
    jdbc.sql(
            "insert into job_requirements (id, job_posting_id, requirement_type, is_mandatory,"
                + " position, skill_name, min_level, education_level, min_years, language,"
                + " min_proficiency, skill_id, skill_link_method, skill_taxonomy_version)"
                + " select id, :posting, t, m, ord - 1, sn, ml, ed, my, la, pr, si, sm, sv"
                + " from unnest(cast(:ids as uuid[]), cast(:types as text[]),"
                + " cast(:mandatory as boolean[]), cast(:skillNames as text[]),"
                + " cast(:minLevels as integer[]), cast(:educations as text[]),"
                + " cast(:minYears as integer[]), cast(:languages as text[]),"
                + " cast(:proficiencies as text[]), cast(:skillIds as uuid[]),"
                + " cast(:linkMethods as text[]), cast(:linkVersions as text[]))"
                + " with ordinality as x(id, t, m, sn, ml, ed, my, la, pr, si, sm, sv, ord)")
        .param(POSTING, id.value())
        .param("ids", requirements.stream().map(r -> UUID.randomUUID()).toArray(UUID[]::new))
        .param("types", requirements.stream().map(r -> r.type().name()).toArray(String[]::new))
        .param(
            "mandatory",
            requirements.stream().map(JobRequirement::mandatory).toArray(Boolean[]::new))
        .param(
            "skillNames",
            requirements.stream().map(JobRequirement::skillName).toArray(String[]::new))
        .param(
            "minLevels",
            requirements.stream().map(JobRequirement::minLevel).toArray(Integer[]::new))
        .param(
            "educations",
            requirements.stream()
                .map(r -> r.educationLevel() == null ? null : r.educationLevel().name())
                .toArray(String[]::new))
        .param(
            "minYears", requirements.stream().map(JobRequirement::minYears).toArray(Integer[]::new))
        .param(
            "languages", requirements.stream().map(JobRequirement::language).toArray(String[]::new))
        .param(
            "proficiencies",
            requirements.stream()
                .map(r -> r.minProficiency() == null ? null : r.minProficiency().name())
                .toArray(String[]::new))
        // ADR-0019: solo un requisito de habilidad puede llevar enlace (`ck_jr_skill_link`).
        .param(
            "skillIds",
            requirements.stream()
                .map(r -> linkOf(r, links))
                .map(l -> l == null ? null : l.skillId())
                .toArray(UUID[]::new))
        .param(
            "linkMethods",
            requirements.stream()
                .map(r -> linkOf(r, links))
                .map(l -> l == null ? null : l.method())
                .toArray(String[]::new))
        .param(
            "linkVersions",
            requirements.stream()
                .map(r -> linkOf(r, links))
                .map(l -> l == null ? null : l.taxonomyVersion())
                .toArray(String[]::new))
        .update();
  }

  private static RequirementSkillLink linkOf(
      JobRequirement requirement, Map<String, RequirementSkillLink> links) {
    return requirement.type() == RequirementType.SKILL ? links.get(requirement.skillName()) : null;
  }

  // ---- re-enlace tras importar la taxonomía (tdd/job-module.md §10.8) ----

  // Por clave y no con `OFFSET`: cada tanda cuesta lo mismo aunque la tabla crezca.
  @Override
  public List<SkillRequirement> page(UUID after, int limit) {
    return jdbc.sql(
            "select id, skill_name from job_requirements where requirement_type = 'SKILL'"
                + " and (cast(:after as uuid) is null or id > :after) order by id limit :limit")
        .param("after", after)
        .param("limit", limit)
        .query(
            (rows, n) ->
                new SkillRequirement(
                    rows.getObject("id", UUID.class), rows.getString("skill_name")))
        .list();
  }

  // Si el requisito se reemplazó entre la lectura y la escritura, ya no existe o su nombre cambió,
  // y no se toca: quien lo reemplazó ya lo enlazó con la versión vigente.
  @Override
  public int relink(List<Relink> rows) {
    if (rows.isEmpty()) {
      return 0;
    }
    return jdbc.sql(
            "update job_requirements r set skill_id = t.skill, skill_link_method = t.method,"
                + " skill_taxonomy_version = t.version"
                + " from unnest(cast(:ids as uuid[]), cast(:names as text[]),"
                + " cast(:skills as uuid[]), cast(:methods as text[]), cast(:versions as text[]))"
                + " as t(id, name, skill, method, version)"
                + " where r.id = t.id and r.skill_name = t.name"
                + " and (r.skill_id, r.skill_link_method, r.skill_taxonomy_version)"
                + " is distinct from (t.skill, t.method, t.version)")
        .param("ids", rows.stream().map(Relink::id).toArray(UUID[]::new))
        .param("names", rows.stream().map(Relink::skillName).toArray(String[]::new))
        .param(
            "skills",
            rows.stream()
                .map(Relink::link)
                .map(l -> l == null ? null : l.skillId())
                .toArray(UUID[]::new))
        .param(
            "methods",
            rows.stream()
                .map(Relink::link)
                .map(l -> l == null ? null : l.method())
                .toArray(String[]::new))
        .param(
            "versions",
            rows.stream()
                .map(Relink::link)
                .map(l -> l == null ? null : l.taxonomyVersion())
                .toArray(String[]::new))
        .update();
  }

  private static JobRequirement requirementOf(ResultSet rows) throws SQLException {
    String education = rows.getString("education_level");
    String proficiency = rows.getString("min_proficiency");
    return new JobRequirement(
        RequirementType.valueOf(rows.getString("requirement_type")),
        rows.getBoolean("is_mandatory"),
        rows.getString("skill_name"),
        smallint(rows, "min_level"),
        education == null ? null : EducationLevel.valueOf(education),
        smallint(rows, "min_years"),
        rows.getString("language"),
        proficiency == null ? null : LanguageProficiency.valueOf(proficiency));
  }

  private static Integer smallint(ResultSet rows, String column) throws SQLException {
    int value = rows.getInt(column);
    return rows.wasNull() ? null : value;
  }
}
