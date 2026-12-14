-- Los candidatos que un reclutador guarda para sí (ADR-0035 §8). Solo identificadores: el nombre se
-- pide a `cv` al mostrar. Se borran al anonimizar cualquiera de las dos cuentas.
create table saved_candidates (
    id uuid primary key,
    recruiter_account_id uuid not null references accounts (id),
    candidate_account_id uuid not null references accounts (id),
    created_at timestamptz not null,
    constraint uq_saved_candidate unique (recruiter_account_id, candidate_account_id),
    constraint ck_sc_not_self check (recruiter_account_id <> candidate_account_id)
);

create index idx_sc_candidate on saved_candidates (candidate_account_id);

-- TD-066: toda tabla nueva lleva seguridad por fila, sin políticas para los roles de la API.
alter table saved_candidates enable row level security;
