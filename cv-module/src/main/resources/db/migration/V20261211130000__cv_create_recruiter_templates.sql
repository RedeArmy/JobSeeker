-- Plantillas de marca del reclutador y el registro de sus exportaciones (BR-CVGEN-01 a 04,
-- tdd/cv-module.md §10.11). La plantilla es solo del reclutador que la creó; el candidato nunca la ve.
create table recruiter_templates (
    id uuid primary key,
    recruiter_account_id uuid not null references accounts (id),
    name text not null,
    -- El nombre de empresa que se muestra en el CV; puede diferir del de la plantilla.
    display_name text,
    primary_color text not null,
    secondary_color text not null,
    footer text,
    -- El logo ya reducido y re-codificado (PNG o JPEG): pequeño y derivado, así que vive en la
    -- fila y no necesita objeto en el almacén ni borrado por la bandeja.
    logo bytea,
    logo_type text,
    version bigint not null,
    created_at timestamptz not null,
    updated_at timestamptz not null,
    constraint ck_rt_name check (char_length(name) between 1 and 80),
    constraint ck_rt_display check (display_name is null or char_length(display_name) <= 120),
    constraint ck_rt_colors check (primary_color ~ '^#[0-9a-f]{6}$' and secondary_color ~ '^#[0-9a-f]{6}$'),
    constraint ck_rt_footer check (footer is null or char_length(footer) <= 200),
    constraint ck_rt_logo check ((logo is null) = (logo_type is null)
        and (logo is null or octet_length(logo) <= 300000)),
    constraint ck_rt_logo_type check (logo_type is null or logo_type in ('image/png', 'image/jpeg')),
    constraint ck_rt_version check (version >= 1)
);

create index idx_rt_owner on recruiter_templates (recruiter_account_id, created_at);

-- Quién exportó el CV de quién, con qué plantilla y si llevó contacto (BR-CVGEN-04). No guarda el
-- PDF: cada exportación se arma al momento con los datos vigentes.
create table branded_cv_exports (
    id uuid primary key,
    recruiter_template_id uuid references recruiter_templates (id) on delete set null,
    recruiter_account_id uuid not null references accounts (id),
    candidate_profile_id uuid not null references candidate_profiles (id),
    include_contact boolean not null,
    created_at timestamptz not null
);

create index idx_bce_recruiter on branded_cv_exports (recruiter_account_id, created_at desc);
create index idx_bce_candidate on branded_cv_exports (candidate_profile_id);
create index idx_bce_template on branded_cv_exports (recruiter_template_id);

alter table recruiter_templates enable row level security;
alter table branded_cv_exports enable row level security;
