-- REQ-R-13, BR-MATCH-11: la valoración de un puntaje por el reclutador (sobre un sugerido) o por el
-- candidato (sobre el suyo). Una por par y lado; la última gana. Guarda el puntaje valorado y su
-- versión para comparar entre versiones del algoritmo. Sin texto libre: solo códigos.
-- Nunca es una etiqueta: sirve para elegir qué pares etiquetar (TD-037).
create table match_feedback (
    candidate_profile_id uuid not null,
    job_posting_id uuid not null,
    rater_role text not null,
    rater_account_id uuid not null,
    verdict text not null,
    reason text,
    overall numeric(5, 2) not null,
    calibrated boolean not null,
    algorithm_version text not null,
    created_at timestamptz not null,
    updated_at timestamptz not null,
    primary key (candidate_profile_id, job_posting_id, rater_role),
    constraint ck_mf_role check (rater_role in ('RECRUITER', 'CANDIDATE')),
    constraint ck_mf_verdict check (verdict in ('USEFUL', 'NOT_USEFUL')),
    constraint ck_mf_reason check (reason is null or reason in
        ('SKILLS', 'EXPERIENCE', 'EDUCATION', 'LOCATION_MODALITY', 'SALARY', 'LANGUAGES', 'OTHER')),
    constraint ck_mf_reason_required check (verdict = 'USEFUL' or reason is not null),
    constraint ck_mf_overall check (overall between 0 and 100)
);

-- La lista para operadores va de lo más reciente a lo más viejo.
create index idx_mf_updated on match_feedback (updated_at desc);
-- La exportación de datos lee lo que cada cuenta valoró.
create index idx_mf_rater on match_feedback (rater_account_id);
