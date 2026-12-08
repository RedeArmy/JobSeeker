-- Reglas de elegibilidad de una vacante (BR-ELIG-01 a 08, data-model.md §4.11). Hijas del agregado
-- `job_postings`: se reemplazan como conjunto, igual que `job_requirements`. Los criterios van en
-- `criteria jsonb` por el modelo genérico de ADR-0007; la forma de cada tipo la valida la aplicación
-- antes de guardar (TDD de job §6) y aquí se repite lo mínimo como última defensa.
create table eligibility_rules (
    id uuid primary key,
    job_posting_id uuid not null references job_postings (id),
    position integer not null,
    -- Catálogo cerrado: sin edad, género ni categorías protegidas (BR-ELIG-01).
    rule_type text not null,
    criteria jsonb not null,
    -- Si es verdadero, quien la incumple no ve la vacante (BR-ELIG-04); si no, solo no puede postular.
    hide_if_not_eligible boolean not null default false,
    -- Desactivar no borra la regla (BR-ELIG-05).
    active boolean not null default true,
    created_at timestamptz not null default now(),
    constraint ck_er_type check (rule_type in ('COUNTRY_OF_RESIDENCE', 'WORK_AUTHORIZATION',
        'ACADEMIC_LEVEL', 'YEARS_OF_EXPERIENCE', 'MODALITY', 'AVAILABILITY_SCHEDULE',
        'LANGUAGE_PROFICIENCY', 'RELOCATION_WILLINGNESS', 'SALARY_EXPECTATION')),
    constraint ck_er_position check (position >= 0),
    constraint ck_er_criteria check (jsonb_typeof(criteria) = 'object'),
    constraint uq_er_position unique (job_posting_id, position)
);

-- El listado y la búsqueda solo miran las reglas activas que ocultan; postular, todas las activas.
create index idx_er_posting_active on eligibility_rules (job_posting_id) where active;
