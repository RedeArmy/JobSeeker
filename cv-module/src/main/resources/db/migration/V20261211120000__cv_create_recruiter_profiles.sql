-- Lo que el perfil de reclutador añade al perfil profesional compartido (BR-ACCT-07, data-model.md
-- §4.5): empresa o agencia y áreas de especialización. Nada de búsqueda de empleo: ni habilidades,
-- ni salario, ni disponibilidad. Una fila por cuenta, creada al guardar; sin fila, ambos vacíos.
create table recruiter_profiles (
    id uuid primary key,
    account_id uuid not null unique references accounts (id),
    company_name text,
    -- Lista JSON de textos cortos; el dominio acota cuántos y de qué largo.
    specialization_areas jsonb not null default '[]'::jsonb,
    version bigint not null,
    created_at timestamptz not null,
    updated_at timestamptz not null,
    constraint ck_rp_company check (company_name is null or char_length(company_name) <= 120),
    constraint ck_rp_areas check (jsonb_typeof(specialization_areas) = 'array'
        and jsonb_array_length(specialization_areas) <= 8),
    constraint ck_rp_version check (version >= 1)
);

alter table recruiter_profiles enable row level security;
