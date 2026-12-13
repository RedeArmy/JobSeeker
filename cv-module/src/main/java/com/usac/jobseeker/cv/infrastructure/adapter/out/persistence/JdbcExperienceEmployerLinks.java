package com.usac.jobseeker.cv.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.cv.application.usecase.relinkexperienceemployers.ExperienceEmployerLinksPort;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Adaptador JDBC del enlace de las experiencias (ADR-0032). El `update` repite el texto leído y
 * solo escribe si el enlace cambia: si la persona editó el empleo entre la lectura y la escritura
 * no se pisa su edición (ya se enlazó al guardar), y repetir la tanda no escribe nada.
 */
public class JdbcExperienceEmployerLinks implements ExperienceEmployerLinksPort {

  private final JdbcClient jdbc;

  public JdbcExperienceEmployerLinks(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public List<Row> page(UUID after, int limit) {
    return jdbc.sql(
            "select id, company, client_company from experiences"
                + " where (cast(:after as uuid) is null or id > :after) order by id limit :limit")
        .param("after", after)
        .param("limit", limit)
        .query(
            (rows, n) ->
                new Row(rows.getObject(1, UUID.class), rows.getString(2), rows.getString(3)))
        .list();
  }

  @Override
  public int relink(List<Link> links) {
    int changed = 0;
    for (Link link : links) {
      changed +=
          jdbc.sql(
                  "update experiences set company_id = :companyId, client_company_id = :clientId"
                      + " where id = :id and company = :company"
                      + " and client_company is not distinct from :client"
                      + " and (company_id is distinct from :companyId"
                      + " or client_company_id is distinct from :clientId)")
              .param("id", link.id())
              .param("company", link.company())
              .param("client", link.clientCompany())
              .param("companyId", link.companyId())
              .param("clientId", link.clientCompanyId())
              .update();
    }
    return changed;
  }
}
