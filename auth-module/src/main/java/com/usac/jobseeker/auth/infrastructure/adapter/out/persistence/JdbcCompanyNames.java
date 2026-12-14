package com.usac.jobseeker.auth.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.auth.application.usecase.getcompanyname.GetCompanyNameUseCase;
import com.usac.jobseeker.auth.application.usecase.suggestcompanynames.CompanyNamePort;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Adaptador JDBC de la búsqueda de empresas por nombre (ADR-0032). */
public class JdbcCompanyNames implements CompanyNamePort, GetCompanyNameUseCase {

  private final JdbcClient jdbc;

  public JdbcCompanyNames(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  // `strpos` y no `like`: lo que se escribe nunca actúa como comodín.
  @Override
  public List<String> containing(String text, int limit) {
    return jdbc.sql(
            "select name from companies where strpos(lower(name), lower(:text)) > 0"
                + " order by lower(name) limit :limit")
        .param("text", text)
        .param("limit", limit)
        .query(String.class)
        .list();
  }

  @Override
  public Optional<String> execute(UUID companyId) {
    return jdbc.sql("select name from companies where id = :id")
        .param("id", companyId)
        .query(String.class)
        .optional();
  }
}
