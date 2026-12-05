package com.usac.jobseeker.job.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.job.application.support.EligibilityRulesStorePort;
import com.usac.jobseeker.job.domain.model.EligibilityRule;
import com.usac.jobseeker.job.domain.model.EligibilityRuleType;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Adaptador JDBC de `eligibility_rules` (ADR-0032). El conjunto se reemplaza completo dentro de la
 * transacción del caso de uso, que ya avanzó la versión de la vacante, con una sola sentencia de
 * inserción, como `job_requirements` (TD-047).
 */
public class JdbcEligibilityRulesRepository implements EligibilityRulesStorePort {

  private static final String POSTING = "posting";

  private final JdbcClient jdbc;

  public JdbcEligibilityRulesRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public List<EligibilityRule> findByPosting(JobPostingId id) {
    return jdbc.sql(
            "select rule_type, hide_if_not_eligible, active, criteria::text as criteria"
                + " from eligibility_rules where job_posting_id = :posting order by position")
        .param(POSTING, id.value())
        .query(
            (rows, n) ->
                EligibilityJson.rule(
                    EligibilityRuleType.valueOf(rows.getString("rule_type")),
                    rows.getBoolean("hide_if_not_eligible"),
                    rows.getBoolean("active"),
                    rows.getString("criteria")))
        .list();
  }

  @Override
  public void replace(JobPostingId id, List<EligibilityRule> rules) {
    jdbc.sql("delete from eligibility_rules where job_posting_id = :posting")
        .param(POSTING, id.value())
        .update();
    if (rules.isEmpty()) {
      return;
    }
    // La posición sale del orden de los arreglos (`with ordinality`, que empieza en 1).
    jdbc.sql(
            "insert into eligibility_rules (id, job_posting_id, position, rule_type, criteria,"
                + " hide_if_not_eligible, active)"
                + " select id, :posting, ord - 1, t, cast(c as jsonb), h, a"
                + " from unnest(cast(:ids as uuid[]), cast(:types as text[]),"
                + " cast(:criteria as text[]), cast(:hide as boolean[]),"
                + " cast(:active as boolean[])) with ordinality as x(id, t, c, h, a, ord)")
        .param(POSTING, id.value())
        .param("ids", rules.stream().map(r -> UUID.randomUUID()).toArray(UUID[]::new))
        .param("types", rules.stream().map(r -> r.type().name()).toArray(String[]::new))
        .param("criteria", rules.stream().map(EligibilityJson::criteria).toArray(String[]::new))
        .param(
            "hide", rules.stream().map(EligibilityRule::hideIfNotEligible).toArray(Boolean[]::new))
        .param("active", rules.stream().map(EligibilityRule::active).toArray(Boolean[]::new))
        .update();
  }
}
