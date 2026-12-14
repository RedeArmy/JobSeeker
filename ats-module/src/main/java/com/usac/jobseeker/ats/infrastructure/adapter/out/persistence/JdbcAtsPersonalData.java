package com.usac.jobseeker.ats.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.auth.application.usecase.exportmydata.PersonalDataPort;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Las postulaciones de una persona como candidata (REQ-C-05). **Sin el motivo de rechazo**: el
 * candidato ve el estado y la etapa pública, nunca el motivo interno (BR-TRACK-03). De las
 * invitaciones no sale quién es la otra persona.
 */
public class JdbcAtsPersonalData implements PersonalDataPort {

  private static final String APPLICATIONS =
      "select coalesce(json_agg(t), '[]'::json)::text from (select a.id, a.job_posting_id,"
          + " a.status, a.stage, a.applied_at, a.updated_at,"
          + " (select coalesce(json_agg(h order by h.changed_at), '[]'::json) from (select"
          + " from_status, to_status, from_stage, to_stage, changed_at"
          + " from application_status_history where application_id = a.id) h) as history,"
          + " (select coalesce(json_agg(s), '[]'::json) from (select canonical_text, created_at"
          + " from application_profile_snapshots where application_id = a.id) s) as profile_sent"
          + " from applications a where a.candidate_account_id = :account order by a.applied_at) t";

  private static final String INVITATIONS =
      "select coalesce(json_agg(t), '[]'::json)::text from (select case when candidate_account_id ="
          + " :account then 'RECEIVED' else 'SENT' end as direction, job_posting_id, status,"
          + " created_at, decided_at from recontact_invitations"
          + " where candidate_account_id = :account or recruiter_account_id = :account"
          + " order by created_at) t";

  // Lo que la persona respondió a solicitudes de información (BR-FUP-04), con la pregunta para que
  // se entienda. No sale quién la pidió.
  private static final String FOLLOW_UPS =
      "select coalesce(json_agg(t), '[]'::json)::text from (select r.application_id, r.status,"
          + " r.created_at, r.responded_at, (select coalesce(json_agg(q order by q.position),"
          + " '[]'::json) from (select i.position, i.prompt, i.answer_value from"
          + " application_follow_up_items i where i.follow_up_request_id = r.id) q) as items"
          + " from application_follow_up_requests r join applications a on a.id = r.application_id"
          + " where a.candidate_account_id = :account order by r.created_at) t";

  // Lo que respondió en el formulario al postular (BR-APPQ-13), con la pregunta y su origen.
  private static final String ANSWERS =
      "select coalesce(json_agg(t), '[]'::json)::text from (select w.application_id, w.position,"
          + " w.question_prompt, w.answer_value, w.source, w.answered_at from application_answers w"
          + " join applications a on a.id = w.application_id where a.candidate_account_id = :account"
          + " order by a.applied_at, w.application_id, w.position) t";

  // Los archivos que subió para responder (BR-APPQ-01): nombre, tipo y tamaño, nunca su contenido
  // ni la clave del almacén.
  private static final String ANSWER_FILES =
      "select coalesce(json_agg(t), '[]'::json)::text from (select id, display_name, file_type,"
          + " size_bytes, uploaded_at, application_id, erased_at is not null as erased"
          + " from answer_files where owner_account_id = :account order by uploaded_at) t";

  // La lista propia del reclutador, sin decir de quién es cada fila. Quien fue guardado no recibe
  // quién lo guardó (BR-DISC-10).
  private static final String SAVED =
      "select coalesce(json_agg(t), '[]'::json)::text from (select id, created_at"
          + " from saved_candidates where recruiter_account_id = :account order by created_at) t";

  private final JdbcClient jdbc;

  public JdbcAtsPersonalData(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public Map<String, String> sections(AccountId account) {
    Map<String, String> sections = new LinkedHashMap<>();
    sections.put("applications", json(APPLICATIONS, account));
    sections.put("invitations", json(INVITATIONS, account));
    sections.put("followUps", json(FOLLOW_UPS, account));
    sections.put("answers", json(ANSWERS, account));
    sections.put("answerFiles", json(ANSWER_FILES, account));
    sections.put("savedCandidates", json(SAVED, account));
    return sections;
  }

  private String json(String sql, AccountId account) {
    return jdbc.sql(sql).param("account", account.value()).query(String.class).single();
  }
}
