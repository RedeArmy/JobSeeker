package com.usac.jobseeker.job.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.job.application.support.HiddenPostings;
import com.usac.jobseeker.job.application.usecase.searchjobpostings.JobSearchStorePort;
import com.usac.jobseeker.job.application.usecase.searchjobpostings.SearchJobPostingsQuery;
import com.usac.jobseeker.job.domain.model.CandidateFacts;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * La búsqueda de vacantes en una sola sentencia (ADR-0023, ADR-0032): SQL constante, filtros
 * opcionales con `is null or`, y la visibilidad aplicada a las dos listas antes de fusionarlas.
 */
public class JdbcJobSearchRepository implements JobSearchStorePort {

  /**
   * La constante de la fusión por rango recíproco; amortigua el peso de las primeras posiciones.
   */
  private static final int RRF_K = 60;

  // El `translate` es el mismo de la columna generada (migración V20261130100100).
  private static final String SEARCH_SQL =
      """
      with asked as (
          select translate(lower(cast(:text as text)),
              'áàäâéèëêíìïîóòöôúùüûñ', 'aaaaeeeeiiiioooouuuun') as plain
      ),
      visible as (
          select p.id, p.status, p.published_at,
              translate(lower(p.title), 'áàäâéèëêíìïîóòöôúùüûñ', 'aaaaeeeeiiiioooouuuun') as title,
              p.search_document || setweight(to_tsvector('spanish'::regconfig, translate(lower(
                  coalesce((select string_agg(r.skill_name, ' ') from job_requirements r
                      where r.job_posting_id = p.id), '')),
                  'áàäâéèëêíìïîóòöôúùüûñ', 'aaaaeeeeiiiioooouuuun')), 'B') as document
          from job_postings p
          where p.status in ('PUBLISHED', 'CLOSED') and p.recruiter_account_id <> :viewer
              and"""
          + HiddenSql.NOT_HIDDEN
          + " and"
          + EligibilitySql.VISIBLE_TO_VIEWER
          + """
              and (not cast(:onlyOpen as boolean) or p.status = 'PUBLISHED')
              and (cast(:modality as text) is null or p.modality = :modality)
              and (cast(:country as text) is null or p.country = :country)
              and (cast(:salaryMin as numeric) is null
                  or (p.salary_currency = :currency and p.salary_period = :period
                      and coalesce(p.salary_max, p.salary_min) >= :salaryMin))
      ),
      words as (
          select v.id, row_number() over (order by
              ts_rank_cd(v.document, websearch_to_tsquery('spanish'::regconfig, a.plain)) desc nulls last,
              word_similarity(a.plain, v.title) desc nulls last,
              v.published_at desc, v.id) as position
          from visible v cross join asked a
          where a.plain is null
              or v.document @@ websearch_to_tsquery('spanish'::regconfig, a.plain)
              or word_similarity(a.plain, v.title) >= :threshold
      ),
      meaning as (
          select v.id, row_number() over (order by s.position) as position
          from unnest(cast(:semantic as uuid[])) with ordinality as s(id, position)
          join visible v on v.id = s.id
      ),
      found as (
          select coalesce(w.id, m.id) as id,
              coalesce(1.0 / (:k + w.position), 0) + coalesce(1.0 / (:k + m.position), 0) as score
          from words w full join meaning m on m.id = w.id
      ),
      ranked as (
          select f.id, row_number() over (order by
              v.status = 'CLOSED', f.score desc, v.published_at desc, f.id) as position
          from found f join visible v on v.id = f.id
      )
      select t.total, r.id
      from (select count(*) as total from ranked) t
      left join (select id, position from ranked order by position limit :limit offset :offset) r
          on true
      order by r.position
      """;

  private final JdbcClient jdbc;
  private final double typoThreshold;

  public JdbcJobSearchRepository(JdbcClient jdbc, double typoThreshold) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
    this.typoThreshold = typoThreshold;
  }

  /**
   * Cada fila trae el total; sin resultados en la página, llega una sola con identificador nulo.
   */
  private record Row(long total, UUID id) {}

  @Override
  public Hits search(
      SearchJobPostingsQuery q, List<UUID> semantic, CandidateFacts facts, HiddenPostings hidden) {
    List<Row> rows =
        HiddenSql.bind(jdbc.sql(SEARCH_SQL), hidden)
            .param("text", q.text())
            .param("viewer", q.viewer().value())
            .param("eligibilityFacts", EligibilityJson.facts(facts))
            .param("onlyOpen", q.onlyOpen())
            .param("modality", q.modality() == null ? null : q.modality().name())
            .param("country", q.country())
            .param("salaryMin", q.salaryMin())
            .param("currency", q.salaryCurrency())
            .param("period", q.salaryPeriod() == null ? null : q.salaryPeriod().name())
            .param("threshold", typoThreshold)
            .param("semantic", semantic.toArray(UUID[]::new))
            .param("k", RRF_K)
            .param("limit", q.size())
            .param("offset", q.offset())
            .query((set, n) -> new Row(set.getLong("total"), set.getObject("id", UUID.class)))
            .list();
    List<JobPostingId> ids = new ArrayList<>();
    for (Row row : rows) {
      if (row.id() != null) {
        ids.add(new JobPostingId(row.id()));
      }
    }
    return new Hits(ids, rows.isEmpty() ? 0 : rows.get(0).total());
  }
}
