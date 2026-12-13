package com.usac.jobseeker.auth.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.auth.application.support.CompanyAliasStorePort;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Adaptador JDBC de `company_aliases` (ADR-0032). La clave es la clave primaria: un nombre es de
 * una sola empresa, y una carrera entre dos operadores la resuelve el índice, no una lectura
 * previa.
 */
public class JdbcCompanyAliasRepository implements CompanyAliasStorePort {

  private static final String COMPANY = "company";
  private static final String KEY = "key";

  private final JdbcClient jdbc;

  public JdbcCompanyAliasRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public List<Alias> aliasesOf(UUID companyId) {
    return jdbc.sql(
            "select alias_key, alias, own_name from company_aliases where company_id = :company"
                + " order by own_name desc, alias_key")
        .param(COMPANY, companyId)
        .query((rows, n) -> new Alias(rows.getString(1), rows.getString(2), rows.getBoolean(3)))
        .list();
  }

  @Override
  public AddResult add(UUID companyId, String key, String alias, Instant now) {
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
                "insert into company_aliases (alias_key, company_id, alias, own_name, created_at)"
                    + " values (:key, :company, :alias, false, :now)"
                    + " on conflict (alias_key) do nothing")
            .param(KEY, key)
            .param(COMPANY, companyId)
            .param("alias", alias)
            .param("now", Timestamp.from(now))
            .update();
    if (inserted > 0) {
      return AddResult.ADDED;
    }
    return companyOf(key).filter(companyId::equals).isPresent()
        ? AddResult.ALREADY_THERE
        : AddResult.TAKEN_BY_ANOTHER;
  }

  @Override
  public boolean remove(UUID companyId, String key) {
    return jdbc.sql(
                "delete from company_aliases where company_id = :company and alias_key = :key"
                    + " and not own_name")
            .param(COMPANY, companyId)
            .param(KEY, key)
            .update()
        == 1;
  }

  @Override
  public Optional<UUID> companyOf(String key) {
    return jdbc.sql("select company_id from company_aliases where alias_key = :key")
        .param(KEY, key)
        .query(UUID.class)
        .optional();
  }

  @Override
  public java.util.Set<UUID> companiesOf(java.util.Collection<String> keys) {
    return java.util.Set.copyOf(
        jdbc.sql(
                "select distinct company_id from company_aliases"
                    + " where alias_key = any(cast(:keys as text[]))")
            .param("keys", keys.toArray(String[]::new))
            .query((rows, n) -> rows.getObject("company_id", UUID.class))
            .list());
  }
}
