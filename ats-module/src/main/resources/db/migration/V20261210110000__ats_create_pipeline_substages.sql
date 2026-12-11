-- Estados internos del reclutador dentro de cada columna pública (REQ-R-01, BR-TRACK-03,
-- tdd/wave-2-completion.md §2). Las columnas siguen siendo las cuatro fijas de `applications.stage`;
-- esto solo añade etiquetas que el candidato nunca ve. Se guardan aparte para no tocar la
-- postulación ni su versión: asignar una etiqueta no es un movimiento.
create table pipeline_substages (
    id uuid primary key,
    job_posting_id uuid not null references job_postings (id),
    stage text not null,
    name text not null,
    position integer not null,
    created_at timestamptz not null,
    constraint ck_ps_stage check (stage in ('NEW', 'REVIEW', 'INTERVIEW', 'OFFER')),
    constraint ck_ps_name check (btrim(name) <> '' and char_length(name) <= 60),
    constraint ck_ps_position check (position >= 0)
);

-- Un nombre por columna y vacante, sin distinguir mayúsculas; también sirve de índice por vacante.
create unique index uq_ps_name on pipeline_substages (job_posting_id, stage, lower(name));

-- Una postulación tiene a lo sumo un estado interno. Si se borra el estado, la postulación sigue en
-- su columna sin etiqueta.
create table application_substages (
    application_id uuid primary key references applications (id),
    substage_id uuid not null references pipeline_substages (id) on delete cascade,
    assigned_at timestamptz not null
);

create index idx_as_substage on application_substages (substage_id);

alter table pipeline_substages enable row level security;
alter table application_substages enable row level security;
