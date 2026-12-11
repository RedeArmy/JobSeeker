-- Mensaje que el reclutador deja para el candidato en cada columna de una vacante (REQ-R-06,
-- tdd/wave-2-completion.md §5). Se muestra **dentro de la aplicación**, en la postulación del
-- candidato, y no en el correo: ADR-0022 fija que el correo no lleva texto libre. Texto plano: lo
-- redacta un tercero y nunca se interpreta como HTML.
create table stage_messages (
    job_posting_id uuid not null references job_postings (id),
    stage text not null,
    body text not null,
    updated_at timestamptz not null,
    primary key (job_posting_id, stage),
    constraint ck_sm_stage check (stage in ('NEW', 'REVIEW', 'INTERVIEW', 'OFFER')),
    constraint ck_sm_body check (btrim(body) <> '' and char_length(body) <= 500)
);

alter table stage_messages enable row level security;
