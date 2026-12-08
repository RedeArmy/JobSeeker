package com.usac.jobseeker.job.infrastructure.adapter.out.persistence;

/**
 * El filtro de elegibilidad del listado y de la búsqueda, en SQL (TDD de job §5, regla 4): una
 * vacante `p` se oculta a quien incumple una regla activa con `hide_if_not_eligible`, salvo que
 * tenga una invitación vigente (BR-ELIG-04, BR-ELIG-10, BR-VIS-08). Es la misma semántica que
 * `EligibilityEvaluator`, escrita contra los datos del candidato en `:eligibilityFacts` ({@link
 * EligibilityJson#facts}); una prueba compara las dos sobre una matriz de casos.
 *
 * <p>Es una constante que se concatena en otras constantes: el SQL sigue sin armarse por petición
 * (ADR-0032). Un dato ausente da nulo, y `coalesce(..., false)` lo convierte en «incumple»
 * (BR-ELIG-08). Se usa `@>` y no `?` porque el signo de interrogación es el marcador de JDBC.
 */
final class EligibilitySql {

  /** Requiere los parámetros `:viewer` (la cuenta) y `:eligibilityFacts` (texto JSON). */
  static final String VISIBLE_TO_VIEWER =
      """
       not exists (
          select 1 from eligibility_rules er
          cross join lateral (select cast(:eligibilityFacts as jsonb) as f) facts
          where er.job_posting_id = p.id and er.active and er.hide_if_not_eligible
              and not coalesce(case er.rule_type
                  when 'COUNTRY_OF_RESIDENCE' then
                      er.criteria -> 'countries' @> jsonb_build_array(facts.f ->> 'country')
                  when 'WORK_AUTHORIZATION' then
                      facts.f -> 'authorizations' @> jsonb_build_array(er.criteria ->> 'country')
                  when 'ACADEMIC_LEVEL' then
                      array_position(array['SECONDARY', 'TECHNICAL', 'BACHELOR',
                          'POSTGRAD_SPECIALIZATION', 'MASTERS', 'DOCTORATE'], facts.f ->> 'level')
                      >= array_position(array['SECONDARY', 'TECHNICAL', 'BACHELOR',
                          'POSTGRAD_SPECIALIZATION', 'MASTERS', 'DOCTORATE'],
                          er.criteria ->> 'minLevel')
                  when 'YEARS_OF_EXPERIENCE' then
                      cast(facts.f ->> 'years' as numeric)
                      >= cast(er.criteria ->> 'minYears' as numeric)
                  when 'MODALITY' then
                      er.criteria -> 'modalities' @> jsonb_build_array(facts.f ->> 'modality')
                  when 'AVAILABILITY_SCHEDULE' then
                      facts.f ->> 'schedule' = er.criteria ->> 'schedule'
                  when 'LANGUAGE_PROFICIENCY' then
                      array_position(array['A1', 'A2', 'B1', 'B2', 'C1', 'C2', 'NATIVE'],
                          facts.f -> 'languages' ->> (er.criteria ->> 'language'))
                      >= array_position(array['A1', 'A2', 'B1', 'B2', 'C1', 'C2', 'NATIVE'],
                          er.criteria ->> 'minProficiency')
                  when 'RELOCATION_WILLINGNESS' then cast(facts.f ->> 'relocation' as boolean)
                  when 'SALARY_EXPECTATION' then
                      facts.f ->> 'salaryCurrency' = er.criteria ->> 'currency'
                      and facts.f ->> 'salaryPeriod' = er.criteria ->> 'period'
                      and cast(facts.f ->> 'salaryMin' as numeric)
                          <= cast(er.criteria ->> 'maxAmount' as numeric)
              end, false)
          and not exists (
              select 1 from candidate_invitations ci
              where ci.job_posting_id = p.id and ci.candidate_account_id = :viewer
                  and ci.revoked_at is null)
      )
      """;

  private EligibilitySql() {}
}
