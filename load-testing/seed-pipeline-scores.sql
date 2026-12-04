-- Segunda fase del sembrado (docs/05-engineering/load-testing.md): los puntajes de las
-- postulaciones del pipeline. Postular por SQL no pasa por `matching`, que guarda el par al postular
-- (ADR-0031); sin estos pares el pipeline se mediría más liviano de lo que es. Toma el desglose de un
-- puntaje real ya calculado (el de la candidata, al consultarlo) y lo reutiliza con un valor
-- distinto por postulación: el tamaño y la forma son los de un desglose real.
\set ON_ERROR_STOP on

insert into compatibility_scores_current (candidate_profile_id, job_posting_id, overall,
                                          completeness, calibrated, algorithm_version, breakdown,
                                          reason)
select a.candidate_profile_id, a.job_posting_id, round((40 + random() * 55)::numeric, 2), 0.8,
       false, s.algorithm_version, s.breakdown, 'APPLIED'
from applications a
cross join (select algorithm_version, breakdown from compatibility_scores_current
            where breakdown <> '{}'::jsonb limit 1) s
where a.job_posting_id = :'pipeline'
on conflict (candidate_profile_id, job_posting_id) do nothing;
