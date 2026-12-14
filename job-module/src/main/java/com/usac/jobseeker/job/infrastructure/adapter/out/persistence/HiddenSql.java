package com.usac.jobseeker.job.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.support.HiddenPostings;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * El filtro del descubrimiento sobre una vacante `p` (ADR-0035 D3, D5, D18), dentro de la consulta
 * para que la paginación y el total no delaten lo oculto. Constante, como el de elegibilidad
 * (ADR-0032): las listas viajan como arreglos.
 */
final class HiddenSql {

  /** Requiere los parámetros `:hiddenRecruiters` y `:hiddenCompanies`. */
  static final String NOT_HIDDEN =
      """
       p.recruiter_account_id <> all(cast(:hiddenRecruiters as uuid[]))
          and (p.company_id is null or p.company_id <> all(cast(:hiddenCompanies as uuid[])))
      """;

  static JdbcClient.StatementSpec bind(JdbcClient.StatementSpec statement, HiddenPostings hidden) {
    return statement
        .param(
            "hiddenRecruiters",
            hidden.recruiters().stream().map(AccountId::value).toArray(UUID[]::new))
        .param("hiddenCompanies", hidden.companies().toArray(UUID[]::new));
  }

  private HiddenSql() {}
}
