package com.usac.jobseeker.ats.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.ats.application.support.FollowUpStorePort;
import com.usac.jobseeker.ats.domain.model.ApplicationId;
import com.usac.jobseeker.ats.domain.model.FollowUpItem;
import com.usac.jobseeker.ats.domain.model.FollowUpRequest;
import com.usac.jobseeker.ats.domain.model.QuestionType;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Adaptador JDBC de `application_follow_up_requests` y sus preguntas (ADR-0032). Las opciones y las
 * respuestas viajan como `text[]` y PostgreSQL las convierte a `jsonb`: no hace falta una librería
 * de JSON en el módulo.
 */
public class JdbcFollowUpRepository implements FollowUpStorePort {

  private static final String ID = "id";
  private static final String REQUEST = "request";
  private static final String APPLICATION = "application";
  private static final String SELECT =
      "select r.id, r.application_id, r.requested_by_account_id, r.status, r.created_at,"
          + " r.responded_at, i.position, i.type, i.prompt, i.required,"
          + " array(select jsonb_array_elements_text(coalesce(i.options, '[]'::jsonb))) as options,"
          + " array(select jsonb_array_elements_text(coalesce(i.answer_value, '[]'::jsonb)))"
          + " as answer, i.answered_at"
          + " from application_follow_up_requests r"
          + " join application_follow_up_items i on i.follow_up_request_id = r.id";

  private final JdbcClient jdbc;

  public JdbcFollowUpRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public void insert(FollowUpRequest request) {
    jdbc.sql(
            "insert into application_follow_up_requests (id, application_id,"
                + " requested_by_account_id, status, created_at) values (:id, :application,"
                + " :by, :status, :at)")
        .param(ID, request.id())
        .param(APPLICATION, request.application().value())
        .param("by", request.requestedBy().value())
        .param("status", request.status().name())
        .param("at", utc(request.createdAt()))
        .update();
    List<FollowUpItem> items = request.items();
    for (int i = 0; i < items.size(); i++) {
      FollowUpItem item = items.get(i);
      jdbc.sql(
              "insert into application_follow_up_items (id, follow_up_request_id, position, type,"
                  + " prompt, required, options) values (:id, :request, :position, :type,"
                  + " :prompt, :required, case when :hasOptions then"
                  + " to_jsonb(cast(:options as text[])) end)")
          .param(ID, UUID.randomUUID())
          .param(REQUEST, request.id())
          .param("position", i)
          .param("type", item.type().name())
          .param("prompt", item.prompt())
          .param("required", item.required())
          .param("hasOptions", !item.options().isEmpty())
          .param("options", item.options().toArray(String[]::new))
          .update();
    }
  }

  @Override
  public Optional<FollowUpRequest> findById(UUID id) {
    return requestsOf(
            jdbc.sql(SELECT + " where r.id = :id order by i.position")
                .param(ID, id)
                .query(Row::of)
                .list())
        .stream()
        .findFirst();
  }

  @Override
  public boolean saveAnswersIfPending(FollowUpRequest answered) {
    boolean won =
        jdbc.sql(
                    "update application_follow_up_requests set status = 'ANSWERED',"
                        + " responded_at = :at where id = :id and status = 'PENDING'")
                .param("at", utc(answered.respondedAt()))
                .param(ID, answered.id())
                .update()
            == 1;
    if (!won) {
      return false;
    }
    List<FollowUpItem> items = answered.items();
    for (int i = 0; i < items.size(); i++) {
      FollowUpItem item = items.get(i);
      jdbc.sql(
              "update application_follow_up_items set answer_value = case when :hasAnswer then"
                  + " to_jsonb(cast(:answer as text[])) end, answered_at = :at"
                  + " where follow_up_request_id = :request and position = :position")
          .param("hasAnswer", !item.answer().isEmpty())
          .param("answer", item.answer().toArray(String[]::new))
          .param("at", item.answeredAt() == null ? null : utc(item.answeredAt()))
          .param(REQUEST, answered.id())
          .param("position", i)
          .update();
    }
    return true;
  }

  @Override
  public List<FollowUpRequest> findByApplication(ApplicationId application) {
    return requestsOf(
        jdbc.sql(
                SELECT
                    + " where r.application_id = :application"
                    + " order by r.created_at, r.id, i.position")
            .param(APPLICATION, application.value())
            .query(Row::of)
            .list());
  }

  @Override
  public long countPending(ApplicationId application) {
    return jdbc.sql(
            "select count(*) from application_follow_up_requests"
                + " where application_id = :application and status = 'PENDING'")
        .param(APPLICATION, application.value())
        .query(Long.class)
        .single();
  }

  @Override
  public int eraseAnswersOf(AccountId candidate) {
    return jdbc.sql(
            "update application_follow_up_items i set answer_value = null"
                + " from application_follow_up_requests r join applications a"
                + " on a.id = r.application_id"
                + " where i.follow_up_request_id = r.id and a.candidate_account_id = :candidate"
                + " and i.answer_value is not null and i.type <> 'FILE_UPLOAD'")
        .param("candidate", candidate.value())
        .update();
  }

  // Una fila por pregunta; se agrupan conservando el orden de la consulta.
  private static List<FollowUpRequest> requestsOf(List<Row> rows) {
    Map<UUID, List<Row>> grouped = new LinkedHashMap<>();
    rows.forEach(r -> grouped.computeIfAbsent(r.id(), k -> new ArrayList<>()).add(r));
    return grouped.values().stream()
        .map(
            group -> {
              Row head = group.get(0);
              return new FollowUpRequest(
                  head.id(),
                  new ApplicationId(head.application()),
                  new AccountId(head.requestedBy()),
                  FollowUpRequest.Status.valueOf(head.status()),
                  group.stream().map(Row::item).toList(),
                  head.createdAt(),
                  head.respondedAt());
            })
        .toList();
  }

  private record Row(
      UUID id,
      UUID application,
      UUID requestedBy,
      String status,
      Instant createdAt,
      Instant respondedAt,
      FollowUpItem item) {

    static Row of(ResultSet rows, int n) throws SQLException {
      return new Row(
          rows.getObject(ID, UUID.class),
          rows.getObject("application_id", UUID.class),
          rows.getObject("requested_by_account_id", UUID.class),
          rows.getString("status"),
          instant(rows, "created_at"),
          instant(rows, "responded_at"),
          new FollowUpItem(
              rows.getString("prompt"),
              QuestionType.valueOf(rows.getString("type")),
              rows.getBoolean("required"),
              strings(rows.getArray("options")),
              strings(rows.getArray("answer")),
              instant(rows, "answered_at")));
    }

    private static List<String> strings(Array array) throws SQLException {
      return array == null ? List.of() : List.of((String[]) array.getArray());
    }

    private static Instant instant(ResultSet rows, String column) throws SQLException {
      OffsetDateTime value = rows.getObject(column, OffsetDateTime.class);
      return value == null ? null : value.toInstant();
    }
  }

  private static OffsetDateTime utc(Instant instant) {
    return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
  }
}
