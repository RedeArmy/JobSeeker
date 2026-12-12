package com.usac.jobseeker.auth.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.auth.application.support.CompanyEmailDomainStorePort;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Adaptador JDBC de `company_email_domains` (ADR-0032). Un dominio es de una sola empresa. */
public class JdbcCompanyEmailDomainRepository implements CompanyEmailDomainStorePort {

  private static final String COMPANY = "company";
  private static final String DOMAIN = "domain";

  private final JdbcClient jdbc;

  public JdbcCompanyEmailDomainRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public List<String> domainsOf(UUID companyId) {
    return jdbc.sql(
            "select domain from company_email_domains where company_id = :company order by domain")
        .param(COMPANY, companyId)
        .query(String.class)
        .list();
  }

  @Override
  public AddResult add(UUID companyId, String domain, Instant now) {
    boolean exists =
        jdbc.sql("select exists (select 1 from companies where id = :company)")
            .param(COMPANY, companyId)
            .query(Boolean.class)
            .single();
    if (!exists) {
      return AddResult.NO_SUCH_COMPANY;
    }
    int inserted =
        jdbc.sql(
                "insert into company_email_domains (company_id, domain, created_at)"
                    + " values (:company, :domain, :now) on conflict (domain) do nothing")
            .param(COMPANY, companyId)
            .param(DOMAIN, domain)
            .param("now", Timestamp.from(now))
            .update();
    if (inserted > 0) {
      return AddResult.ADDED;
    }
    boolean mine =
        jdbc.sql(
                "select exists (select 1 from company_email_domains where company_id = :company"
                    + " and domain = :domain)")
            .param(COMPANY, companyId)
            .param(DOMAIN, domain)
            .query(Boolean.class)
            .single();
    return mine ? AddResult.ALREADY_THERE : AddResult.TAKEN_BY_ANOTHER;
  }

  @Override
  public boolean remove(UUID companyId, String domain) {
    return jdbc.sql(
                "delete from company_email_domains where company_id = :company and domain = :domain")
            .param(COMPANY, companyId)
            .param(DOMAIN, domain)
            .update()
        == 1;
  }
}
