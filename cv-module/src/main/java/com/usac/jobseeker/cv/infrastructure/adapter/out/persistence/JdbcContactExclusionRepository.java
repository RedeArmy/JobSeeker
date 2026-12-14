package com.usac.jobseeker.cv.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.usecase.getcontactrestrictions.ContactRestrictionsPort;
import com.usac.jobseeker.cv.application.usecase.gethiddenrecruiting.HiddenListsPort;
import com.usac.jobseeker.cv.application.usecase.managecompanyexclusions.CompanyExclusion;
import com.usac.jobseeker.cv.application.usecase.managecompanyexclusions.CompanyExclusionStorePort;
import com.usac.jobseeker.cv.application.usecase.managerecruiterexclusions.RecruiterExclusion;
import com.usac.jobseeker.cv.application.usecase.managerecruiterexclusions.RecruiterExclusionStorePort;
import com.usac.jobseeker.cv.domain.model.CandidateProfileId;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Las listas de exclusión del descubrimiento (ADR-0035 §4), con SQL constante (ADR-0032). */
public class JdbcContactExclusionRepository
    implements CompanyExclusionStorePort,
        RecruiterExclusionStorePort,
        HiddenListsPort,
        ContactRestrictionsPort {

  private static final String JOIN_PROFILE =
      " join candidate_profiles c on c.id = x.candidate_profile_id";
  private static final String PROFILE = "profile";
  private static final String RECRUITER = "recruiter";
  private static final String CANDIDATE = "candidate";
  private static final String ID = "id";
  private static final String ACCOUNT_ID = "account_id";
  private static final String OF_CANDIDATE = " where c.account_id = :candidate";

  private final JdbcClient jdbc;

  public JdbcContactExclusionRepository(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  // ---- empresas que excluye el candidato ----

  @Override
  public List<CompanyExclusion> list(CandidateProfileId profile) {
    return jdbc.sql(
            "select id, company_name, created_at from candidate_company_exclusions"
                + " where candidate_profile_id = :profile order by lower(company_name)")
        .param(PROFILE, profile.value())
        .query(
            (rows, n) ->
                new CompanyExclusion(
                    rows.getObject(ID, UUID.class),
                    rows.getString("company_name"),
                    rows.getTimestamp("created_at").toInstant()))
        .list();
  }

  @Override
  public boolean insert(CandidateProfileId profile, CompanyExclusion exclusion, String nameKey) {
    return jdbc.sql(
                "insert into candidate_company_exclusions"
                    + " (id, candidate_profile_id, company_name, name_key, created_at)"
                    + " values (:id, :profile, :name, :key, :at) on conflict do nothing")
            .param("key", nameKey)
            .param(ID, exclusion.id())
            .param(PROFILE, profile.value())
            .param("name", exclusion.companyName())
            .param("at", Timestamp.from(exclusion.createdAt()))
            .update()
        == 1;
  }

  @Override
  public boolean delete(CandidateProfileId profile, UUID id) {
    return jdbc.sql(
                "delete from candidate_company_exclusions"
                    + " where id = :id and candidate_profile_id = :profile")
            .param(ID, id)
            .param(PROFILE, profile.value())
            .update()
        == 1;
  }

  // ---- candidatos que excluye un reclutador ----

  @Override
  public List<RecruiterExclusion> list(AccountId recruiter) {
    return jdbc.sql(
            "select candidate_profile_id, created_at from recruiter_candidate_exclusions"
                + " where recruiter_account_id = :recruiter"
                + " order by created_at desc, candidate_profile_id")
        .param(RECRUITER, recruiter.value())
        .query(
            (rows, n) ->
                new RecruiterExclusion(
                    rows.getObject("candidate_profile_id", UUID.class),
                    rows.getTimestamp("created_at").toInstant()))
        .list();
  }

  @Override
  public int count(AccountId recruiter) {
    return jdbc.sql(
            "select count(*) from recruiter_candidate_exclusions"
                + " where recruiter_account_id = :recruiter")
        .param(RECRUITER, recruiter.value())
        .query(Integer.class)
        .single();
  }

  @Override
  public Optional<AccountId> ownerOf(UUID candidateProfileId) {
    return jdbc.sql("select account_id from candidate_profiles where id = :profile")
        .param(PROFILE, candidateProfileId)
        .query((rows, n) -> new AccountId(rows.getObject(ACCOUNT_ID, UUID.class)))
        .optional();
  }

  @Override
  public void insert(AccountId recruiter, RecruiterExclusion exclusion) {
    jdbc.sql(
            "insert into recruiter_candidate_exclusions"
                + " (recruiter_account_id, candidate_profile_id, created_at)"
                + " values (:recruiter, :profile, :at) on conflict do nothing")
        .param(RECRUITER, recruiter.value())
        .param(PROFILE, exclusion.candidateProfileId())
        .param("at", Timestamp.from(exclusion.createdAt()))
        .update();
  }

  @Override
  public boolean delete(AccountId recruiter, UUID candidateProfileId) {
    return jdbc.sql(
                "delete from recruiter_candidate_exclusions"
                    + " where recruiter_account_id = :recruiter and candidate_profile_id = :profile")
            .param(RECRUITER, recruiter.value())
            .param(PROFILE, candidateProfileId)
            .update()
        == 1;
  }

  // ---- lo que se oculta a un candidato ----

  @Override
  public List<String> excludedCompanyNames(AccountId candidate) {
    return jdbc.sql(
            "select x.company_name from candidate_company_exclusions x"
                + JOIN_PROFILE
                + OF_CANDIDATE)
        .param(CANDIDATE, candidate.value())
        .query(String.class)
        .list();
  }

  @Override
  public Set<AccountId> excludedAccounts(AccountId candidate) {
    return Set.copyOf(
        jdbc.sql(
                "select x.excluded_account_id as account_id"
                    + " from candidate_availability_exclusions x"
                    + JOIN_PROFILE
                    + OF_CANDIDATE)
            .param(CANDIDATE, candidate.value())
            .query((rows, n) -> new AccountId(rows.getObject(ACCOUNT_ID, UUID.class)))
            .list());
  }

  @Override
  public Set<AccountId> recruitersWhoExcluded(AccountId candidate) {
    return Set.copyOf(
        jdbc.sql(
                "select x.recruiter_account_id from recruiter_candidate_exclusions x"
                    + JOIN_PROFILE
                    + OF_CANDIDATE)
            .param(CANDIDATE, candidate.value())
            .query((rows, n) -> new AccountId(rows.getObject("recruiter_account_id", UUID.class)))
            .list());
  }

  // ---- a quién no puede contactar un reclutador (ADR-0035 §2) ----

  @Override
  public Set<AccountId> whoExcludedCompany(Collection<String> nameKeys) {
    if (nameKeys.isEmpty()) {
      return Set.of();
    }
    return accounts(
        jdbc.sql(
                "select c.account_id from candidate_company_exclusions x"
                    + JOIN_PROFILE
                    + " where x.name_key = any(cast(:keys as text[]))")
            .param("keys", nameKeys.toArray(String[]::new)));
  }

  @Override
  public Set<AccountId> excludedByRecruiter(AccountId recruiter) {
    return accounts(
        jdbc.sql(
                "select c.account_id from recruiter_candidate_exclusions x"
                    + JOIN_PROFILE
                    + " where x.recruiter_account_id = :recruiter")
            .param(RECRUITER, recruiter.value()));
  }

  @Override
  public Set<AccountId> whoExcludedAccount(AccountId recruiter) {
    return accounts(
        jdbc.sql(
                "select c.account_id from candidate_availability_exclusions x"
                    + JOIN_PROFILE
                    + " where x.excluded_account_id = :recruiter")
            .param(RECRUITER, recruiter.value()));
  }

  @Override
  public Set<AccountId> employedAt(UUID companyId, LocalDate today) {
    return accounts(
        jdbc.sql(
                "select p.account_id from experiences e"
                    + " join professional_profiles p on p.id = e.professional_profile_id"
                    + " where (e.company_id = :company or e.client_company_id = :company)"
                    + " and (e.end_date is null or e.end_date >= :today)")
            .param("company", companyId)
            .param("today", today));
  }

  private static Set<AccountId> accounts(JdbcClient.StatementSpec statement) {
    return Set.copyOf(
        statement.query((rows, n) -> new AccountId(rows.getObject(ACCOUNT_ID, UUID.class))).list());
  }
}
