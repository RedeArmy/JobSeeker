package com.usac.jobseeker.job.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.support.HiddenPostings;
import com.usac.jobseeker.job.application.support.JobPostingStorePort;
import com.usac.jobseeker.job.application.support.PostingTransferPort;
import com.usac.jobseeker.job.domain.model.CandidateFacts;
import com.usac.jobseeker.job.domain.model.JobDetails;
import com.usac.jobseeker.job.domain.model.JobPosting;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import com.usac.jobseeker.job.domain.model.JobStatus;
import com.usac.jobseeker.job.domain.model.RecruitingStage;
import com.usac.jobseeker.job.domain.model.SalaryPeriod;
import com.usac.jobseeker.job.domain.model.SalaryRange;
import com.usac.jobseeker.job.domain.model.WorkModality;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.core.simple.JdbcClient.StatementSpec;

/**
 * Adaptador JDBC de `job_postings` (`data-model.md` §4.6). Las lecturas **excluyen** las eliminadas
 * (BR-JOB-09): la fila se conserva por integridad referencial, pero para el resto del sistema ya no
 * existe. La actualización escribe la fila completa condicionada a la versión: es el
 * *compare-and-set* que hace seguras a la vez la edición, las transiciones manuales y, en la Ola 3,
 * los lotes (TDD de job §5, regla 1).
 */
public class JdbcJobPostingRepository implements JobPostingStorePort, PostingTransferPort {

  private static final String ID = "id";
  private static final String VIEWER = "viewer";
  private static final String FACTS = "eligibilityFacts";
  private static final String OWNER = "owner";
  private static final String LIMIT = "limit";
  private static final String OFFSET = "offset";
  private static final String COMPANY = "company";
  private static final String NOW = "now";
  private static final String COLUMNS =
      "id, recruiter_account_id, title, description, modality, country, salary_min, salary_max,"
          + " salary_currency, salary_period, status, accepting_applications, recruiting_stage,"
          + " version, created_at, updated_at, published_at, closed_at, archived_at, deleted_at";
  private static final String SELECT = "select " + COLUMNS + " from job_postings";

  private final JdbcClient jdbc;

  public JdbcJobPostingRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public Optional<JobPosting> findById(JobPostingId id) {
    return jdbc.sql(SELECT + " where id = :id and status <> 'DELETED'")
        .param(ID, id.value())
        .query((rows, n) -> postingOf(rows))
        .optional();
  }

  @Override
  public List<JobPosting> findAllByIds(Collection<JobPostingId> ids) {
    if (ids.isEmpty()) {
      return List.of();
    }
    return jdbc.sql(SELECT + " where id = any(:ids) and status <> 'DELETED'")
        .param("ids", ids.stream().map(JobPostingId::value).toArray(UUID[]::new))
        .query((rows, n) -> postingOf(rows))
        .list();
  }

  // BR-JOB-09: la fila de una eliminada se conserva justo para esto, que el candidato la siga
  // viendo.
  @Override
  public List<JobPosting> findAllByIdsIncludingDeleted(Collection<JobPostingId> ids) {
    if (ids.isEmpty()) {
      return List.of();
    }
    return jdbc.sql(SELECT + " where id = any(:ids)")
        .param("ids", ids.stream().map(JobPostingId::value).toArray(UUID[]::new))
        .query((rows, n) -> postingOf(rows))
        .list();
  }

  // idx_jp_recruiter (cuenta, creación desc) sirve el filtro y el orden; `id` desempata para que
  // una página no repita ni salte filas con la misma fecha.
  @Override
  public List<JobPosting> findOwned(
      AccountId owner, Optional<UUID> activeCompany, long offset, int limit) {
    return jdbc.sql(
            SELECT
                + " where recruiter_account_id = :owner and status <> 'DELETED'"
                // Sin empresa activa el parámetro es nulo y solo quedan las personales.
                + " and (company_id is null or company_id = cast(:company as uuid))"
                + " order by created_at desc, id limit :limit offset :offset")
        .param(OWNER, owner.value())
        .param(COMPANY, activeCompany.orElse(null))
        .param(LIMIT, limit)
        .param(OFFSET, offset)
        .query((rows, n) -> postingOf(rows))
        .list();
  }

  @Override
  public long countOwned(AccountId owner, Optional<UUID> activeCompany) {
    return jdbc.sql(
            "select count(*) from job_postings where recruiter_account_id = :owner"
                + " and status <> 'DELETED'"
                + " and (company_id is null or company_id = cast(:company as uuid))")
        .param(OWNER, owner.value())
        .param(COMPANY, activeCompany.orElse(null))
        .query(Long.class)
        .single();
  }

  // BR-JOB-11: el estado visible se filtra aquí, en SQL, nunca después en memoria (TDD de job §5,
  // regla 4). Las cerradas van detrás de las publicadas: siguen visibles, pero ya no reciben.
  @Override
  public List<JobPosting> findVisibleToCandidates(
      AccountId viewer, CandidateFacts facts, HiddenPostings hidden, long offset, int limit) {
    return HiddenSql.bind(
            jdbc.sql(
                SELECT
                    + " p where status in ('PUBLISHED', 'CLOSED') and recruiter_account_id <> :viewer"
                    + " and"
                    + HiddenSql.NOT_HIDDEN
                    + " and"
                    + EligibilitySql.VISIBLE_TO_VIEWER
                    + " order by status = 'CLOSED', published_at desc, id"
                    + " limit :limit offset :offset"),
            hidden)
        .param(VIEWER, viewer.value())
        .param(FACTS, EligibilityJson.facts(facts))
        .param(LIMIT, limit)
        .param(OFFSET, offset)
        .query((rows, n) -> postingOf(rows))
        .list();
  }

  @Override
  public long countVisibleToCandidates(
      AccountId viewer, CandidateFacts facts, HiddenPostings hidden) {
    return HiddenSql.bind(
            jdbc.sql(
                "select count(*) from job_postings p where status in ('PUBLISHED', 'CLOSED')"
                    + " and recruiter_account_id <> :viewer and"
                    + HiddenSql.NOT_HIDDEN
                    + " and"
                    + EligibilitySql.VISIBLE_TO_VIEWER),
            hidden)
        .param(VIEWER, viewer.value())
        .param(FACTS, EligibilityJson.facts(facts))
        .query(Long.class)
        .single();
  }

  @Override
  public boolean isHidden(JobPostingId posting, HiddenPostings hidden) {
    return HiddenSql.bind(
            jdbc.sql(
                "select exists (select 1 from job_postings p where p.id = :id and not ("
                    + HiddenSql.NOT_HIDDEN
                    + "))"),
            hidden)
        .param("id", posting.value())
        .query(Boolean.class)
        .single();
  }

  // idx_jp_closed (parcial sobre `CLOSED`) sirve el barrido; el orden por cierre hace que, si hay
  // más que una tanda, las más viejas salgan primero y ninguna se quede esperando.
  @Override
  public List<JobPosting> findClosedUntil(java.time.Instant cutoff, int limit) {
    return jdbc.sql(
            SELECT
                + " where status = 'CLOSED' and closed_at <= :cutoff order by closed_at, id"
                + " limit :limit")
        .param("cutoff", java.sql.Timestamp.from(cutoff))
        .param(LIMIT, limit)
        .query((rows, n) -> postingOf(rows))
        .list();
  }

  // idx_jp_recruiter sirve el filtro por cuenta; pocas filas por cuenta, sin paginar.
  @Override
  public List<JobPosting> findPublishedOwnedBy(AccountId owner) {
    return jdbc.sql(
            SELECT + " where recruiter_account_id = :owner and status = 'PUBLISHED' order by id")
        .param(OWNER, owner.value())
        .query((rows, n) -> postingOf(rows))
        .list();
  }

  // ---- empresa y traspasos (BR-JOB-24 y 25) ----

  @Override
  public Optional<UUID> companyOf(JobPostingId posting) {
    return jdbc.sql("select company_id from job_postings where id = :id")
        .param(ID, posting.value())
        .query((rows, n) -> Optional.ofNullable(rows.getObject("company_id", UUID.class)))
        .optional()
        .flatMap(company -> company);
  }

  @Override
  public void tagCompany(JobPostingId posting, UUID companyId) {
    jdbc.sql("update job_postings set company_id = :company where id = :id")
        .param(COMPANY, companyId)
        .param(ID, posting.value())
        .update();
  }

  // Una sola sentencia: el cambio de dueño y su registro van juntos. La versión sube para que una
  // edición que el anterior dueño tuviera abierta falle en vez de pisar la vacante.
  @Override
  public int transfer(AccountId from, AccountId to, UUID companyId, Reason reason, Instant now) {
    return jdbc.sql(
            "with moved as (update job_postings set recruiter_account_id = :target,"
                + " version = version + 1, updated_at = :now where recruiter_account_id = :owner"
                + " and company_id = :company and status in ('PUBLISHED', 'CLOSED') returning id)"
                + " insert into job_posting_transfers (id, job_posting_id, from_account_id,"
                + " to_account_id, reason, transferred_at)"
                + " select gen_random_uuid(), id, :owner, :target, :reason, :now from moved")
        .param("target", to.value())
        .param(NOW, utc(now))
        .param(OWNER, from.value())
        .param(COMPANY, companyId)
        .param("reason", reason.name())
        .update();
  }

  // Si quien la recibió la borró entre medias, no se resucita.
  @Override
  public int revertDeletionTransfers(AccountId original, Instant now) {
    return jdbc.sql(
            "with reverted as (update job_posting_transfers set reverted_at = :now"
                + " where from_account_id = :owner and reason = 'DELETION' and reverted_at is null"
                + " returning job_posting_id)"
                + " update job_postings p set recruiter_account_id = :owner, version = version + 1,"
                + " updated_at = :now from (select distinct job_posting_id from reverted) r"
                + " where p.id = r.job_posting_id and p.status <> 'DELETED'")
        .param(NOW, utc(now))
        .param(OWNER, original.value())
        .update();
  }

  @Override
  public List<CompanyPosting> findCompanyProcesses(int limit) {
    return jdbc.sql(
            "select "
                + COLUMNS
                + ", company_id from job_postings where company_id is not null"
                + " and status in ('PUBLISHED', 'CLOSED') order by updated_at, id limit :limit")
        .param(LIMIT, limit)
        .query(
            (rows, n) ->
                new CompanyPosting(postingOf(rows), rows.getObject("company_id", UUID.class)))
        .list();
  }

  @Override
  public boolean assign(JobPostingId posting, AccountId from, AccountId to, Instant now) {
    return jdbc.sql(
                "with moved as (update job_postings set recruiter_account_id = :target,"
                    + " version = version + 1, updated_at = :now where id = :id"
                    + " and recruiter_account_id = :owner and company_id is not null returning id)"
                    + " insert into job_posting_transfers (id, job_posting_id, from_account_id,"
                    + " to_account_id, reason, transferred_at)"
                    + " select gen_random_uuid(), id, :owner, :target, 'ASSIGNED', :now from moved")
            .param("target", to.value())
            .param(NOW, utc(now))
            .param(ID, posting.value())
            .param(OWNER, from.value())
            .update()
        == 1;
  }

  @Override
  public List<UUID> findFormerProcesses(AccountId account, Optional<UUID> activeCompany) {
    return jdbc.sql(
            "select id from job_postings where recruiter_account_id = :owner"
                + " and company_id is not null"
                + " and company_id is distinct from cast(:company as uuid)"
                + " union select t.job_posting_id from job_posting_transfers t"
                + " join job_postings p on p.id = t.job_posting_id"
                + " where t.from_account_id = :owner and t.reason in ('LEFT_COMPANY', 'ASSIGNED')"
                + " and p.company_id is distinct from cast(:company as uuid)")
        .param(OWNER, account.value())
        .param(COMPANY, activeCompany.orElse(null))
        .query(UUID.class)
        .list();
  }

  @Override
  public List<JobPosting> findPublishedOfCompany(AccountId owner, UUID companyId) {
    return jdbc.sql(
            SELECT
                + " where recruiter_account_id = :owner and company_id = :company"
                + " and status = 'PUBLISHED' order by id")
        .param(OWNER, owner.value())
        .param(COMPANY, companyId)
        .query((rows, n) -> postingOf(rows))
        .list();
  }

  // El candado de transacción por reclutador pone en fila las publicaciones de una misma cuenta:
  // sin
  // él, dos simultáneas contarían ambas «una menos que el tope» y pasarían las dos. Es por cuenta,
  @Override
  public boolean hasPublished(AccountId owner) {
    return jdbc.sql(
            "select exists (select 1 from job_postings where recruiter_account_id = :owner"
                + " and status = 'PUBLISHED')")
        .param(OWNER, owner.value())
        .query(Boolean.class)
        .single();
  }

  // así que no frena a otros reclutadores, y se libera solo al terminar la transacción.
  @Override
  public long lockAndCountPublished(AccountId owner) {
    jdbc.sql("select pg_advisory_xact_lock(hashtextextended(:key, 0))")
        .param("key", "job_publish:" + owner)
        .query()
        .singleRow();
    return jdbc.sql(
            "select count(*) from job_postings where recruiter_account_id = :owner"
                + " and status = 'PUBLISHED'")
        .param(OWNER, owner.value())
        .query(Long.class)
        .single();
  }

  @Override
  public void insert(JobPosting posting) {
    bind(
            jdbc.sql(
                "insert into job_postings (id, recruiter_account_id, title, description, modality,"
                    + " country, salary_min, salary_max, salary_currency, salary_period, status,"
                    + " accepting_applications, recruiting_stage, version, created_at, updated_at,"
                    + " published_at, closed_at, archived_at, deleted_at)"
                    + " values (:id, :owner, :title, :description, :modality, :country, :salaryMin,"
                    + " :salaryMax, :currency, :period, :status, :accepting, :stage, :version,"
                    + " :createdAt, :updatedAt, :publishedAt, :closedAt, :archivedAt, :deletedAt)"),
            posting)
        .param(OWNER, posting.recruiterAccountId().value())
        .param("createdAt", utc(posting.createdAt()))
        .update();
  }

  // La condición sobre `version` es el bloqueo optimista: si otra edición o transición ya la
  // avanzó, no se actualiza ninguna fila y quien llama sabe que perdió la carrera. El dueño y la
  // fecha de creación no se escriben: no cambian nunca.
  @Override
  public boolean updateIfVersion(JobPosting posting, long expectedVersion) {
    return bind(
                jdbc.sql(
                    "update job_postings set title = :title, description = :description,"
                        + " modality = :modality, country = :country, salary_min = :salaryMin,"
                        + " salary_max = :salaryMax, salary_currency = :currency,"
                        + " salary_period = :period, status = :status,"
                        + " accepting_applications = :accepting, recruiting_stage = :stage,"
                        + " version = :version, updated_at = :updatedAt,"
                        + " published_at = :publishedAt, closed_at = :closedAt,"
                        + " archived_at = :archivedAt, deleted_at = :deletedAt"
                        + " where id = :id and version = :expected"),
                posting)
            .param("expected", expectedVersion)
            .update()
        == 1;
  }

  private static StatementSpec bind(StatementSpec sql, JobPosting posting) {
    JobDetails d = posting.details();
    SalaryRange salary = d.salary();
    return sql.param(ID, posting.id().value())
        .param("title", d.title())
        .param("description", d.description())
        .param("modality", d.modality() == null ? null : d.modality().name())
        .param("country", d.country())
        .param("salaryMin", salary == null ? null : salary.min())
        .param("salaryMax", salary == null ? null : salary.max())
        .param("currency", salary == null ? null : salary.currency())
        .param("period", salary == null ? null : salary.period().name())
        .param("status", posting.status().name())
        .param("accepting", posting.acceptingApplications())
        .param("stage", posting.recruitingStage().name())
        .param("version", posting.version())
        .param("updatedAt", utc(posting.updatedAt()))
        .param("publishedAt", utc(posting.publishedAt()))
        .param("closedAt", utc(posting.closedAt()))
        .param("archivedAt", utc(posting.archivedAt()))
        .param("deletedAt", utc(posting.deletedAt()));
  }

  private static JobPosting postingOf(ResultSet rows) throws SQLException {
    String modality = rows.getString("modality");
    String period = rows.getString("salary_period");
    SalaryRange salary =
        period == null
            ? null
            : new SalaryRange(
                rows.getBigDecimal("salary_min"),
                rows.getBigDecimal("salary_max"),
                rows.getString("salary_currency"),
                SalaryPeriod.valueOf(period));
    JobDetails details =
        new JobDetails(
            rows.getString("title"),
            rows.getString("description"),
            modality == null ? null : WorkModality.valueOf(modality),
            rows.getString("country"),
            salary);
    return new JobPosting(
        new JobPostingId(rows.getObject(ID, UUID.class)),
        new AccountId(rows.getObject("recruiter_account_id", UUID.class)),
        details,
        JobStatus.valueOf(rows.getString("status")),
        rows.getBoolean("accepting_applications"),
        RecruitingStage.valueOf(rows.getString("recruiting_stage")),
        rows.getLong("version"),
        instant(rows, "created_at"),
        instant(rows, "updated_at"),
        instant(rows, "published_at"),
        instant(rows, "closed_at"),
        instant(rows, "archived_at"),
        instant(rows, "deleted_at"));
  }

  private static Instant instant(ResultSet rows, String column) throws SQLException {
    OffsetDateTime value = rows.getObject(column, OffsetDateTime.class);
    return value == null ? null : value.toInstant();
  }

  private static OffsetDateTime utc(Instant instant) {
    return instant == null ? null : OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
  }
}
