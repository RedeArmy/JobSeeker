package com.usac.jobseeker.auth.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.auth.application.support.CompanyAliasStorePort.AddResult;
import com.usac.jobseeker.auth.application.support.CompanyAliasStorePort.Alias;
import com.usac.jobseeker.auth.infrastructure.AuthPostgres;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Alias de empresa contra Postgres real (ADR-0032). */
class JdbcCompanyAliasRepositoryTest {

  private static final Instant NOW = Instant.now().truncatedTo(ChronoUnit.MICROS);

  private final JdbcClient jdbc = JdbcClient.create(AuthPostgres.dataSource());
  private final JdbcCompanyAliasRepository aliases = new JdbcCompanyAliasRepository(jdbc);

  private UUID company(String name) {
    UUID id = UUID.randomUUID();
    jdbc.sql("insert into companies (id, name, created_at) values (:id, :name, now())")
        .param("id", id)
        .param("name", name + " " + id)
        .update();
    return id;
  }

  private static String key() {
    return "alias " + UUID.randomUUID();
  }

  @Test
  void anAliasBelongsToOneCompanyAndRepeatingItChangesNothing() {
    UUID acme = company("Acme");
    UUID other = company("Otra");
    String key = key();

    assertThat(aliases.add(acme, key, "Acme GT", NOW)).isEqualTo(AddResult.ADDED);
    assertThat(aliases.add(acme, key, "Acme GT", NOW)).isEqualTo(AddResult.ALREADY_THERE);
    assertThat(aliases.add(other, key, "Acme GT", NOW)).isEqualTo(AddResult.TAKEN_BY_ANOTHER);
    assertThat(aliases.add(UUID.randomUUID(), key(), "X", NOW))
        .isEqualTo(AddResult.NO_SUCH_COMPANY);
    assertThat(aliases.companyOf(key)).contains(acme);
    assertThat(aliases.aliasesOf(acme)).containsExactly(new Alias(key, "Acme GT", false));
  }

  @Test
  void removingAnAliasWorksOnceAndTheOwnNameCannotBeRemoved() {
    UUID acme = company("Acme");
    String key = key();
    String ownKey = key();
    jdbc.sql(
            "insert into company_aliases (alias_key, company_id, alias, own_name, created_at)"
                + " values (:key, :company, 'Acme', true, now())")
        .param("key", ownKey)
        .param("company", acme)
        .update();
    aliases.add(acme, key, "Acme GT", NOW);

    assertThat(aliases.remove(acme, key)).isTrue();
    assertThat(aliases.remove(acme, key)).isFalse();
    assertThat(aliases.remove(acme, ownKey)).isFalse();
    assertThat(aliases.companyOf(ownKey)).contains(acme);
  }
}
