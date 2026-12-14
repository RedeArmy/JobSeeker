-- Exclusiones del descubrimiento (ADR-0035 §4, D5 y D6). La de empresas guarda el nombre escrito y
-- no un identificador: se resuelve al consultar contra las empresas registradas, así vale también
-- para una que se registre después y nadie puede sondear desde aquí cuáles existen.

create table candidate_company_exclusions (
    id uuid primary key,
    candidate_profile_id uuid not null references candidate_profiles (id),
    company_name text not null,
    created_at timestamptz not null default now(),
    constraint ck_cce_name_length check (char_length(company_name) <= 120)
);

create unique index uq_cce_candidate_name
    on candidate_company_exclusions (candidate_profile_id, lower(company_name));

alter table candidate_company_exclusions enable row level security;

-- Personal de cada reclutador, no de su empresa (D6).
create table recruiter_candidate_exclusions (
    recruiter_account_id uuid not null references accounts (id),
    candidate_profile_id uuid not null references candidate_profiles (id),
    created_at timestamptz not null default now(),
    primary key (recruiter_account_id, candidate_profile_id)
);

-- La clave ya sirve «a quién excluí»; este sirve «quién me excluyó», al listar vacantes (D18).
create index idx_rce_candidate on recruiter_candidate_exclusions (candidate_profile_id);

alter table recruiter_candidate_exclusions enable row level security;
