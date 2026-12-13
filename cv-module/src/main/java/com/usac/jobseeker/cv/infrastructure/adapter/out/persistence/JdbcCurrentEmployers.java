package com.usac.jobseeker.cv.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.usecase.getcurrentemployers.CurrentEmployersPort;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Adaptador JDBC de los empleadores activos (ADR-0032, ADR-0035 D3). «Activo» se evalúa contra la
 * fecha que llega y no al guardar, así un puesto temporal vencido deja de contar solo (D52). Solo
 * salen identificadores: nunca el texto del empleo.
 */
public class JdbcCurrentEmployers implements CurrentEmployersPort {

  private final JdbcClient jdbc;

  public JdbcCurrentEmployers(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public Map<AccountId, Set<UUID>> activeOn(LocalDate today, Collection<AccountId> accounts) {
    UUID[] ids = accounts.stream().map(AccountId::value).toArray(UUID[]::new);
    Map<AccountId, Set<UUID>> byAccount = new HashMap<>();
    jdbc.sql(
            "select p.account_id, e.company_id, e.client_company_id from experiences e"
                + " join professional_profiles p on p.id = e.professional_profile_id"
                + " where p.account_id = any(:accounts)"
                + " and (e.company_id is not null or e.client_company_id is not null)"
                + " and (e.end_date is null or e.end_date >= :today)")
        .param("accounts", ids)
        .param("today", today)
        .query(
            (rows, n) -> {
              Set<UUID> companies =
                  byAccount.computeIfAbsent(
                      new AccountId(rows.getObject(1, UUID.class)), k -> new HashSet<>());
              add(companies, rows.getObject(2, UUID.class));
              add(companies, rows.getObject(3, UUID.class));
              return null;
            })
        .list();
    return byAccount;
  }

  private static void add(Set<UUID> companies, UUID company) {
    if (company != null) {
      companies.add(company);
    }
  }
}
