package com.usac.jobseeker.cv.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.infrastructure.CvPostgres;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Medición del costo de las consultas de exclusión de la elegibilidad de contacto (ADR-0035 §2) con
 * el volumen de NFR-SCAL-02; **no** es una prueba de regresión y solo corre con
 * `-Drestrictions.measure=true`, sobre una base desechable.
 */
@EnabledIfSystemProperty(named = "restrictions.measure", matches = "true")
class ContactRestrictionsMeasurementTest {

  private static final int PROFILES = 10_000;
  private static final int RUNS = 200;

  private final JdbcClient jdbc = JdbcClient.create(CvPostgres.dataSource());
  private final JdbcContactExclusionRepository repository =
      new JdbcContactExclusionRepository(jdbc);

  @Test
  void measure() {
    UUID recruiter = UUID.randomUUID();
    UUID company = UUID.randomUUID();
    seed(recruiter, company);
    AccountId who = new AccountId(recruiter);

    System.out.printf("%n| Consulta | Cuentas | p50 ms | p95 ms |%n|---|---|---|---|%n");
    report("Excluidos por el reclutador", () -> repository.excludedByRecruiter(who));
    report(
        "Excluyeron a la empresa",
        () -> repository.whoExcludedCompany(List.of("empresa de carga")));
    report("Excluyeron a la cuenta", () -> repository.whoExcludedAccount(who));
    report("Empleados en la empresa", () -> repository.employedAt(company, LocalDate.now()));
  }

  private void report(String name, Supplier<Set<AccountId>> query) {
    List<Double> times = new ArrayList<>();
    int rows = 0;
    for (int i = 0; i < RUNS; i++) {
      long start = System.nanoTime();
      rows = query.get().size();
      times.add((System.nanoTime() - start) / 1e6);
    }
    assertThat(rows).as(name).isPositive();
    Collections.sort(times);
    System.out.printf(
        "| %s | %d | %.1f | %.1f |%n",
        name, rows, times.get(RUNS / 2), times.get((int) Math.ceil(RUNS * 0.95) - 1));
  }

  // Cada perfil con tres puestos; 5 % trabaja hoy en la empresa, 10 % la excluyó, 10 % excluyó la
  // cuenta y el reclutador excluyó a 500: bastante más de lo que se espera de una empresa real.
  private void seed(UUID recruiter, UUID company) {
    jdbc.sql(
            "insert into accounts (id, is_candidate_enabled) select md5('a' || gs)::uuid, true from"
                + " generate_series(1, :n) gs")
        .param("n", PROFILES)
        .update();
    jdbc.sql("insert into accounts (id, is_recruiter_enabled) values (:id, true)")
        .param("id", recruiter)
        .update();
    jdbc.sql(
            "insert into accounts (id, is_recruiter_enabled) select md5('r' || gs)::uuid, true from"
                + " generate_series(0, 299) gs")
        .update();
    run(
        "insert into professional_profiles (id, account_id, full_name, version)"
            + " select md5('p' || gs)::uuid, md5('a' || gs)::uuid, 'Perfil ' || gs, 1"
            + " from generate_series(1, :n) gs");
    run(
        "insert into candidate_profiles (id, account_id, contact_email, discoverable,"
            + " availability_status, version) select md5('c' || gs)::uuid, md5('a' || gs)::uuid,"
            + " 'c' || gs || '@example.test', true, 'OPEN', 1 from generate_series(1, :n) gs");
    jdbc.sql(
            "insert into experiences (id, professional_profile_id, company, title, start_date,"
                + " end_date, company_id) select gen_random_uuid(), md5('p' || gs)::uuid, 'Otra',"
                + " 'Puesto', date '2020-01-01', case when k = 0 then null else date '2021-01-01'"
                + " end, case when k = 0 and gs % 20 = 0 then :company else md5('o' || (gs % 200))"
                + "::uuid end from generate_series(1, :n) gs, generate_series(0, 2) k")
        .param("company", company)
        .param("n", PROFILES)
        .update();
    run(
        "insert into candidate_company_exclusions (id, candidate_profile_id, company_name,"
            + " name_key, created_at) select gen_random_uuid(), md5('c' || gs)::uuid,"
            + " 'Empresa de carga', case when gs % 10 = 0 then 'empresa de carga' else 'otra ' ||"
            + " (gs % 300) end, now() from generate_series(1, :n) gs");
    jdbc.sql(
            "insert into candidate_availability_exclusions (id, candidate_profile_id,"
                + " excluded_account_id, created_at) select gen_random_uuid(), md5('c' || gs)::uuid,"
                + " case when gs % 10 = 1 then :recruiter else md5('r' || (gs % 300))::uuid end,"
                + " now() from generate_series(1, :n) gs")
        .param("recruiter", recruiter)
        .param("n", PROFILES)
        .update();
    jdbc.sql(
            "insert into recruiter_candidate_exclusions (recruiter_account_id,"
                + " candidate_profile_id, created_at) select :recruiter, md5('c' || gs)::uuid, now()"
                + " from generate_series(1, 500) gs")
        .param("recruiter", recruiter)
        .update();
    jdbc.sql("analyze").update();
  }

  private void run(String sql) {
    jdbc.sql(sql).param("n", PROFILES).update();
  }
}
