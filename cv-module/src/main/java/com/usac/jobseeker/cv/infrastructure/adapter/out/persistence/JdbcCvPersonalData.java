package com.usac.jobseeker.cv.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.auth.application.usecase.exportmydata.ExportedFile;
import com.usac.jobseeker.auth.application.usecase.exportmydata.PersonalDataPort;
import com.usac.jobseeker.common.application.storage.ObjectStoragePort;
import com.usac.jobseeker.common.application.storage.StoredObjectKey;
import com.usac.jobseeker.common.domain.error.UpstreamUnavailableException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * El perfil de una persona y sus archivos (REQ-C-05). El SQL es constante (ADR-0032). Si el almacén
 * no responde, el resto se exporta igual y el archivo queda anotado como no disponible.
 */
public class JdbcCvPersonalData implements PersonalDataPort {

  private static final Logger LOG = LoggerFactory.getLogger(JdbcCvPersonalData.class);
  private static final String ACCOUNT = "account";

  private static final Map<String, String> QUERIES = buildQueries();

  private static final String CV_FILES =
      "select f.object_key, f.display_name, f.file_type from candidate_cv_files f"
          + " join candidate_profiles c on c.id = f.candidate_profile_id"
          + " where c.account_id = :account and f.object_key is not null and f.deleted_at is null"
          + " order by f.uploaded_at";

  private static final String PHOTO =
      "select profile_photo_key, profile_photo_type from professional_profiles"
          + " where account_id = :account and profile_photo_key is not null";

  private final JdbcClient jdbc;
  private final ObjectStoragePort storage;

  public JdbcCvPersonalData(JdbcClient jdbc, ObjectStoragePort storage) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
    this.storage = Objects.requireNonNull(storage, "storage");
  }

  private static Map<String, String> buildQueries() {
    Map<String, String> q = new LinkedHashMap<>();
    q.put(
        "professionalProfile",
        "select coalesce(json_agg(t), '[]'::json)::text from (select full_name, headline, bio,"
            + " updated_at from professional_profiles where account_id = :account) t");
    q.put(
        "experiences",
        "select coalesce(json_agg(t), '[]'::json)::text from (select e.company, e.title,"
            + " e.start_date, e.end_date, e.description, e.term, e.client_company, e.schedule, e.relationship from experiences e join"
            + " professional_profiles p on p.id = e.professional_profile_id"
            + " where p.account_id = :account order by e.start_date) t");
    q.put(
        "experienceProposals",
        "select coalesce(json_agg(t), '[]'::json)::text from (select title, company, start_date,"
            + " status, created_at, decided_at from experience_proposals"
            + " where account_id = :account order by created_at) t");
    q.put(
        "education",
        "select coalesce(json_agg(t), '[]'::json)::text from (select e.institution, e.degree,"
            + " e.level, e.completion_date from education_entries e join professional_profiles p"
            + " on p.id = e.professional_profile_id where p.account_id = :account"
            + " order by e.completion_date) t");
    q.put(
        "certifications",
        "select coalesce(json_agg(t), '[]'::json)::text from (select c.name,"
            + " c.issuing_organization, c.issue_date, c.expiration_date, c.credential_url from"
            + " certifications c join professional_profiles p on p.id = c.professional_profile_id"
            + " where p.account_id = :account order by c.name) t");
    q.put(
        "projects",
        "select coalesce(json_agg(t), '[]'::json)::text from (select r.name, r.description,"
            + " r.type, r.role, r.start_date, r.end_date, r.url from projects r join"
            + " professional_profiles p on p.id = r.professional_profile_id"
            + " where p.account_id = :account order by r.name) t");
    q.put(
        "recruiterProfile",
        "select coalesce(json_agg(t), '[]'::json)::text from (select company_name,"
            + " specialization_areas, updated_at from recruiter_profiles"
            + " where account_id = :account) t");
    // Las plantillas de marca son del reclutador; el logo es una imagen derivada y no se exporta.
    q.put(
        "recruiterTemplates",
        "select coalesce(json_agg(t), '[]'::json)::text from (select name, display_name,"
            + " primary_color, secondary_color, footer, (logo is not null) as has_logo, created_at,"
            + " updated_at from recruiter_templates where recruiter_account_id = :account"
            + " order by created_at) t");
    q.put(
        "brandedCvExports",
        "select coalesce(json_agg(t), '[]'::json)::text from (select created_at, include_contact"
            + " from branded_cv_exports where recruiter_account_id = :account"
            + " order by created_at) t");
    q.put(
        "candidateProfile",
        "select coalesce(json_agg(t), '[]'::json)::text from (select contact_email, contact_phone,"
            + " discoverable, availability_status, country_of_residence, desired_modality,"
            + " preferred_work_schedule, relocation_willingness, salary_expectation_min,"
            + " salary_expectation_max, salary_currency, salary_period, updated_at"
            + " from candidate_profiles where account_id = :account) t");
    q.put(
        "skills",
        "select coalesce(json_agg(t), '[]'::json)::text from (select s.raw_name, s.proficiency,"
            + " s.source from candidate_skills s join candidate_profiles c"
            + " on c.id = s.candidate_profile_id where c.account_id = :account"
            + " order by s.raw_name) t");
    q.put(
        "languages",
        "select coalesce(json_agg(t), '[]'::json)::text from (select l.language, l.proficiency"
            + " from candidate_languages l join candidate_profiles c"
            + " on c.id = l.candidate_profile_id where c.account_id = :account"
            + " order by l.language) t");
    q.put(
        "workAuthorizations",
        "select coalesce(json_agg(t), '[]'::json)::text from (select w.country from"
            + " candidate_work_authorizations w join candidate_profiles c"
            + " on c.id = w.candidate_profile_id where c.account_id = :account"
            + " order by w.country) t");
    // La lista de exclusión es de la persona: son las cuentas que ella eligió.
    q.put(
        "availabilityExclusions",
        "select coalesce(json_agg(t), '[]'::json)::text from (select x.excluded_account_id,"
            + " x.created_at from candidate_availability_exclusions x join candidate_profiles c"
            + " on c.id = x.candidate_profile_id where c.account_id = :account"
            + " order by x.created_at) t");
    q.put(
        "companyExclusions",
        "select coalesce(json_agg(t), '[]'::json)::text from (select x.company_name,"
            + " x.created_at from candidate_company_exclusions x join candidate_profiles c"
            + " on c.id = x.candidate_profile_id where c.account_id = :account"
            + " order by x.created_at) t");
    // La lista de un reclutador es suya; el candidato nunca recibe quién lo excluyó (ADR-0035 §4).
    q.put(
        "candidateExclusions",
        "select coalesce(json_agg(t), '[]'::json)::text from (select candidate_profile_id,"
            + " created_at from recruiter_candidate_exclusions"
            + " where recruiter_account_id = :account order by created_at) t");
    q.put(
        "cvFiles",
        "select coalesce(json_agg(t), '[]'::json)::text from (select f.display_name, f.file_type,"
            + " f.size_bytes, f.is_current, f.uploaded_at, f.deleted_at from candidate_cv_files f"
            + " join candidate_profiles c on c.id = f.candidate_profile_id"
            + " where c.account_id = :account order by f.uploaded_at) t");
    return q;
  }

  @Override
  public Map<String, String> sections(AccountId account) {
    Map<String, String> sections = new LinkedHashMap<>();
    QUERIES.forEach(
        (name, sql) ->
            sections.put(
                name, jdbc.sql(sql).param(ACCOUNT, account.value()).query(String.class).single()));
    return sections;
  }

  @Override
  public List<ExportedFile> files(AccountId account) {
    List<ExportedFile> files = new ArrayList<>();
    jdbc.sql(CV_FILES)
        .param(ACCOUNT, account.value())
        .query(
            (rows, n) ->
                file(
                    "cv/" + (n + 1) + "-" + safeName(rows.getString("display_name")),
                    rows.getString("object_key")))
        .list()
        .forEach(files::add);
    jdbc.sql(PHOTO)
        .param(ACCOUNT, account.value())
        .query(
            (rows, n) ->
                file(
                    "photo." + rows.getString("profile_photo_type").toLowerCase(Locale.ROOT),
                    rows.getString("profile_photo_key")))
        .list()
        .forEach(files::add);
    return files;
  }

  private ExportedFile file(String path, String key) {
    return new ExportedFile(path, () -> read(new StoredObjectKey(key)));
  }

  private Optional<byte[]> read(StoredObjectKey key) {
    try {
      return storage.get(key);
    } catch (UpstreamUnavailableException unavailable) {
      LOG.warn("event=export_file_unavailable El almacén no entregó un archivo", unavailable);
      return Optional.empty();
    }
  }

  // El nombre acaba siendo una ruta dentro del paquete: nada de separadores ni de rutas relativas.
  static String safeName(String name) {
    String clean = name.replaceAll("[^\\p{L}\\p{N}._ -]", "_").replaceAll("\\.{2,}", "_").strip();
    return clean.isEmpty() ? "archivo" : clean;
  }
}
