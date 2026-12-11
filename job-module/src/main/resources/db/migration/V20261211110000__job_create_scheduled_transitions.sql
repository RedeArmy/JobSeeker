-- Transiciones programadas de una vacante (BR-JOB-12 a 20 y 29, tdd/job-module.md §10.11). Es una
-- entidad hija del agregado `job_postings`. Su estado es el de la programación y no el de la vacante.
create table job_posting_scheduled_transitions (
    id uuid primary key,
    job_posting_id uuid not null references job_postings (id),
    from_status text not null,
    to_status text not null,
    -- Siempre en UTC: la zona en que el reclutador la escribió es cosa de la pantalla.
    scheduled_at timestamptz not null,
    state text not null default 'PENDING',
    skip_reason text,
    created_at timestamptz not null,
    resolved_at timestamptz,
    constraint ck_jpst_pair check ((from_status, to_status) in (
        ('DRAFT', 'PUBLISHED'), ('PUBLISHED', 'CLOSED'), ('CLOSED', 'PUBLISHED'),
        ('ARCHIVED', 'DELETED'))),
    constraint ck_jpst_state check (state in ('PENDING', 'EXECUTED', 'CANCELLED', 'SKIPPED')),
    constraint ck_jpst_skip_reason check (skip_reason is null or skip_reason in ('POSTING_GONE',
        'EXPIRED', 'STATE_CHANGED', 'PUBLISHING_DENIED', 'OWNER_NOT_RECRUITER',
        'REQUIRED_TO_PUBLISH')),
    constraint ck_jpst_skipped check ((state = 'SKIPPED') = (skip_reason is not null)),
    constraint ck_jpst_resolved check ((state = 'PENDING') = (resolved_at is null))
);

-- BR-JOB-15: a lo sumo una pendiente por destino y vacante. Es la última defensa; el caso de uso
-- ya cancela la anterior antes de insertar.
create unique index uq_jpst_pending_to on job_posting_scheduled_transitions (job_posting_id, to_status)
    where state = 'PENDING';

-- El proceso de ejecución recorre solo las pendientes, por fecha.
create index idx_jpst_due on job_posting_scheduled_transitions (scheduled_at) where state = 'PENDING';

-- Las de una vacante, para listarlas (la clave foránea queda cubierta por el primer índice).
create index idx_jpst_posting on job_posting_scheduled_transitions (job_posting_id, scheduled_at desc);

alter table job_posting_scheduled_transitions enable row level security;
