-- Búsquedas de vacantes guardadas con alerta (REQ-C-02, tdd/wave-2-completion.md §6). Cada una guarda
-- lo que la persona buscó (texto, modalidad y país) y con qué frecuencia quiere un aviso. A lo sumo
-- 10 por cuenta, lo impone el caso de uso. `last_checked_at` marca hasta dónde ya se miró: una alerta
-- cuenta solo lo publicado después.
create table saved_job_searches (
    id uuid primary key,
    account_id uuid not null references accounts (id),
    query_text text,
    modality text,
    country text,
    only_open boolean not null default true,
    frequency text not null,
    created_at timestamptz not null,
    last_checked_at timestamptz not null,
    constraint ck_sjs_text check (query_text is null or (btrim(query_text) <> ''
        and char_length(query_text) <= 200)),
    constraint ck_sjs_modality check (modality is null or modality in ('REMOTE', 'HYBRID', 'ONSITE')),
    constraint ck_sjs_country check (country is null or country ~ '^[A-Z]{2}$'),
    constraint ck_sjs_frequency check (frequency in ('DAILY', 'WEEKLY')),
    constraint ck_sjs_some check (query_text is not null or modality is not null or country is not null)
);

create index idx_sjs_account on saved_job_searches (account_id, created_at);

-- El barrido de alertas recorre las búsquedas por antigüedad de su última revisión.
create index idx_sjs_checked on saved_job_searches (last_checked_at);

alter table saved_job_searches enable row level security;
