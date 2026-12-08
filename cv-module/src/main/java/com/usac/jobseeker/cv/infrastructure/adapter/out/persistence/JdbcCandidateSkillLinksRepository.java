package com.usac.jobseeker.cv.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.cv.application.usecase.relinkcandidateskills.CandidateSkillLinksPort;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

/** El re-enlace por tandas de `candidate_skills` (`tdd/cv-module.md` §10.9). */
public class JdbcCandidateSkillLinksRepository implements CandidateSkillLinksPort {

  private final JdbcClient jdbc;

  public JdbcCandidateSkillLinksRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  // Por clave y no con `OFFSET`: cada tanda cuesta lo mismo aunque la tabla crezca.
  @Override
  public List<SkillRow> page(UUID after, int limit) {
    return jdbc.sql(
            "select id, raw_name from candidate_skills"
                + " where (cast(:after as uuid) is null or id > :after) order by id limit :limit")
        .param("after", after)
        .param("limit", limit)
        .query(
            (rows, n) -> new SkillRow(rows.getObject("id", UUID.class), rows.getString("raw_name")))
        .list();
  }

  // Si la fila se reemplazó entre la lectura y la escritura, el nombre ya no coincide y no se toca:
  // quien la reemplazó ya la enlazó con la versión vigente.
  @Override
  public int relink(List<Relink> rows) {
    if (rows.isEmpty()) {
      return 0;
    }
    return jdbc.sql(
            "update candidate_skills c set skill_id = t.skill, skill_link_method = t.method,"
                + " skill_taxonomy_version = t.version"
                + " from unnest(cast(:ids as uuid[]), cast(:names as text[]),"
                + " cast(:skills as uuid[]), cast(:methods as text[]), cast(:versions as text[]))"
                + " as t(id, name, skill, method, version)"
                + " where c.id = t.id and c.raw_name = t.name"
                + " and (c.skill_id, c.skill_link_method, c.skill_taxonomy_version)"
                + " is distinct from (t.skill, t.method, t.version)")
        .param("ids", rows.stream().map(Relink::id).toArray(UUID[]::new))
        .param("names", rows.stream().map(Relink::rawName).toArray(String[]::new))
        .param(
            "skills",
            rows.stream()
                .map(r -> r.link() == null ? null : r.link().skillId())
                .toArray(UUID[]::new))
        .param(
            "methods",
            rows.stream()
                .map(r -> r.link() == null ? null : r.link().method())
                .toArray(String[]::new))
        .param(
            "versions",
            rows.stream()
                .map(Relink::link)
                .map(l -> l == null ? null : l.taxonomyVersion())
                .toArray(String[]::new))
        .update();
  }
}
