package com.usac.jobseeker.cv.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.usecase.managerecruitertemplates.RecruiterTemplateStorePort;
import com.usac.jobseeker.cv.application.usecase.renderbrandedcv.BrandedCvExportStorePort;
import com.usac.jobseeker.cv.domain.model.CandidateProfileId;
import com.usac.jobseeker.cv.domain.model.RecruiterTemplate;
import com.usac.jobseeker.cv.domain.model.TemplateBranding;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Adaptador JDBC de `recruiter_templates` y `branded_cv_exports` (data-model.md §4.9, ADR-0032).
 * Toda lectura y escritura lleva el dueño: una plantilla ajena no se encuentra (BR-CVGEN-01). El
 * tope por reclutador se hace exacto con un candado de transacción propio de la cuenta.
 */
public class JdbcRecruiterTemplateRepository
    implements RecruiterTemplateStorePort, BrandedCvExportStorePort {

  private static final String OWNER = "owner";
  private static final String ID = "id";
  private static final String NAME = "name";
  private static final String DISPLAY = "display";
  private static final String PRIMARY = "primary";
  private static final String SECONDARY = "secondary";
  private static final String FOOTER = "footer";
  private static final String UPDATED = "updated";
  private static final String VERSION = "version";
  private static final String COLUMNS =
      "id, recruiter_account_id, name, display_name, primary_color, secondary_color, footer, logo,"
          + " logo_type, version, created_at, updated_at";

  private final JdbcClient jdbc;

  public JdbcRecruiterTemplateRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public List<RecruiterTemplate> findByOwner(AccountId owner) {
    return jdbc.sql(
            "select "
                + COLUMNS
                + " from recruiter_templates where recruiter_account_id = :owner"
                + " order by created_at, id")
        .param(OWNER, owner.value())
        .query((rows, n) -> template(rows))
        .list();
  }

  @Override
  public Optional<RecruiterTemplate> findOwned(AccountId owner, UUID id) {
    return jdbc.sql(
            "select "
                + COLUMNS
                + " from recruiter_templates where id = :id and recruiter_account_id = :owner")
        .param(ID, id)
        .param(OWNER, owner.value())
        .query((rows, n) -> template(rows))
        .optional();
  }

  @Override
  public boolean insertIfUnderLimit(RecruiterTemplate template, int limit) {
    jdbc.sql("select pg_advisory_xact_lock(hashtextextended(:key, 0))")
        .param("key", "recruiter_templates:" + template.recruiterAccountId().value())
        .query()
        .singleValue();
    long current =
        jdbc.sql("select count(*) from recruiter_templates where recruiter_account_id = :owner")
            .param(OWNER, template.recruiterAccountId().value())
            .query(Long.class)
            .single();
    if (current >= limit) {
      return false;
    }
    TemplateBranding b = template.branding();
    jdbc.sql(
            "insert into recruiter_templates (id, recruiter_account_id, name, display_name,"
                + " primary_color, secondary_color, footer, version, created_at, updated_at)"
                + " values (:id, :owner, :name, :display, :primary, :secondary, :footer, :version,"
                + " :updated, :updated)")
        .param(ID, template.id())
        .param(OWNER, template.recruiterAccountId().value())
        .param(NAME, b.name())
        .param(DISPLAY, b.displayName())
        .param(PRIMARY, b.primaryColor())
        .param(SECONDARY, b.secondaryColor())
        .param(FOOTER, b.footer())
        .param(VERSION, template.version())
        .param(UPDATED, Timestamp.from(template.updatedAt()))
        .update();
    return true;
  }

  @Override
  public boolean updateIfVersion(RecruiterTemplate template, long expectedVersion) {
    TemplateBranding b = template.branding();
    return jdbc.sql(
                "update recruiter_templates set name = :name, display_name = :display,"
                    + " primary_color = :primary, secondary_color = :secondary, footer = :footer,"
                    + " version = :version, updated_at = :updated"
                    + " where id = :id and recruiter_account_id = :owner and version = :expected")
            .param(NAME, b.name())
            .param(DISPLAY, b.displayName())
            .param(PRIMARY, b.primaryColor())
            .param(SECONDARY, b.secondaryColor())
            .param(FOOTER, b.footer())
            .param(VERSION, template.version())
            .param(UPDATED, Timestamp.from(template.updatedAt()))
            .param(ID, template.id())
            .param(OWNER, template.recruiterAccountId().value())
            .param("expected", expectedVersion)
            .update()
        == 1;
  }

  @Override
  public boolean replaceLogo(AccountId owner, UUID id, byte[] logo, String logoType, Instant now) {
    return jdbc.sql(
                "update recruiter_templates set logo = :logo, logo_type = :type,"
                    + " version = version + 1, updated_at = :updated"
                    + " where id = :id and recruiter_account_id = :owner")
            .param("logo", logo)
            .param("type", logoType)
            .param(UPDATED, Timestamp.from(now))
            .param(ID, id)
            .param(OWNER, owner.value())
            .update()
        == 1;
  }

  @Override
  public boolean delete(AccountId owner, UUID id) {
    return jdbc.sql(
                "delete from recruiter_templates where id = :id and recruiter_account_id = :owner")
            .param(ID, id)
            .param(OWNER, owner.value())
            .update()
        == 1;
  }

  @Override
  public void insert(
      UUID id,
      UUID templateId,
      AccountId recruiter,
      CandidateProfileId candidate,
      boolean includeContact,
      Instant now) {
    jdbc.sql(
            "insert into branded_cv_exports (id, recruiter_template_id, recruiter_account_id,"
                + " candidate_profile_id, include_contact, created_at) values (:id, :template,"
                + " :recruiter, :candidate, :contact, :created)")
        .param(ID, id)
        .param("template", templateId)
        .param("recruiter", recruiter.value())
        .param("candidate", candidate.value())
        .param("contact", includeContact)
        .param("created", Timestamp.from(now))
        .update();
  }

  private static RecruiterTemplate template(ResultSet rows) throws SQLException {
    return new RecruiterTemplate(
        rows.getObject("id", UUID.class),
        new AccountId(rows.getObject("recruiter_account_id", UUID.class)),
        new TemplateBranding(
            rows.getString(NAME),
            rows.getString("display_name"),
            rows.getString("primary_color"),
            rows.getString("secondary_color"),
            rows.getString(FOOTER)),
        rows.getBytes("logo"),
        rows.getString("logo_type"),
        rows.getLong(VERSION),
        rows.getObject("created_at", OffsetDateTime.class).toInstant(),
        rows.getObject("updated_at", OffsetDateTime.class).toInstant());
  }
}
