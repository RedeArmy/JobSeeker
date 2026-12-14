package com.usac.jobseeker.cv.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.usecase.getcandidateidentities.CandidateIdentity;
import com.usac.jobseeker.cv.application.usecase.getcandidateidentities.CandidateIdentityReadPort;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Adaptador JDBC de las identidades (ADR-0032): tres consultas para toda la página. */
public class JdbcCandidateIdentityReader implements CandidateIdentityReadPort {

  private static final String IDS = "ids";
  private static final String CANDIDATE = "candidate_id";

  // El valor vivo de `discoverable`: la copia de `matching` puede ir un evento por detrás
  // (BR-DATA-03).
  private static final String VISIBLE =
      " join professional_profiles p on p.account_id = c.account_id"
          + " where c.id = any(cast(:ids as uuid[])) and c.discoverable"
          + " and c.anonymized_at is null and p.anonymized_at is null";

  private final JdbcClient jdbc;

  public JdbcCandidateIdentityReader(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  private record Person(UUID id, UUID account, String fullName, String headline, String bio) {}

  @Override
  public Map<UUID, Found> discoverable(Collection<UUID> candidateProfileIds) {
    UUID[] ids = candidateProfileIds.toArray(UUID[]::new);
    List<Person> people =
        jdbc.sql(
                "select c.id as candidate_id, c.account_id, p.full_name, p.headline, p.bio"
                    + " from candidate_profiles c"
                    + VISIBLE)
            .param(IDS, ids)
            .query(
                (rows, n) ->
                    new Person(
                        rows.getObject(CANDIDATE, UUID.class),
                        rows.getObject("account_id", UUID.class),
                        rows.getString("full_name"),
                        rows.getString("headline"),
                        rows.getString("bio")))
            .list();
    Map<UUID, List<CandidateIdentity.Position>> positions = positions(ids);
    Map<UUID, List<CandidateIdentity.Study>> studies = studies(ids);
    Map<UUID, Found> found = new HashMap<>();
    for (Person person : people) {
      found.put(
          person.id(),
          new Found(
              new AccountId(person.account()),
              new CandidateIdentity(
                  person.fullName(),
                  person.headline(),
                  person.bio(),
                  positions.getOrDefault(person.id(), List.of()),
                  studies.getOrDefault(person.id(), List.of()))));
    }
    return found;
  }

  private Map<UUID, List<CandidateIdentity.Position>> positions(UUID[] ids) {
    Map<UUID, List<CandidateIdentity.Position>> found = new HashMap<>();
    jdbc.sql(
            "select c.id as candidate_id, e.title, e.company, e.start_date, e.end_date"
                + " from candidate_profiles c"
                + " join professional_profiles pp on pp.account_id = c.account_id"
                + " join experiences e on e.professional_profile_id = pp.id"
                + " where c.id = any(cast(:ids as uuid[]))"
                + " order by e.start_date desc, e.id")
        .param(IDS, ids)
        .query(
            (rows, n) ->
                found
                    .computeIfAbsent(rows.getObject(CANDIDATE, UUID.class), k -> new ArrayList<>())
                    .add(
                        new CandidateIdentity.Position(
                            rows.getString("title"),
                            rows.getString("company"),
                            rows.getObject("start_date", LocalDate.class),
                            rows.getObject("end_date", LocalDate.class))))
        .list();
    return found;
  }

  private Map<UUID, List<CandidateIdentity.Study>> studies(UUID[] ids) {
    Map<UUID, List<CandidateIdentity.Study>> found = new HashMap<>();
    jdbc.sql(
            "select c.id as candidate_id, e.degree, e.institution, e.completion_date"
                + " from candidate_profiles c"
                + " join professional_profiles pp on pp.account_id = c.account_id"
                + " join education_entries e on e.professional_profile_id = pp.id"
                + " where c.id = any(cast(:ids as uuid[]))"
                + " order by e.completion_date desc nulls first, e.id")
        .param(IDS, ids)
        .query(
            (rows, n) ->
                found
                    .computeIfAbsent(rows.getObject(CANDIDATE, UUID.class), k -> new ArrayList<>())
                    .add(
                        new CandidateIdentity.Study(
                            rows.getString("degree"),
                            rows.getString("institution"),
                            rows.getObject("completion_date", LocalDate.class))))
        .list();
    return found;
  }
}
