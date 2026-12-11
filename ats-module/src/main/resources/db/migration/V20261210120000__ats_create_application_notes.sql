-- Notas internas del reclutador sobre una postulación (REQ-R-02, tdd/wave-2-completion.md §3). Las ve
-- quien gestiona la vacante y nunca el candidato. Al anonimizar al candidato (BR-DATA-05) el texto se
-- vacía y la fila queda con sus fechas: no se borra, para no perder el rastro de que hubo una nota.
create table application_notes (
    id uuid primary key,
    application_id uuid not null references applications (id),
    author_account_id uuid not null references accounts (id),
    body text not null,
    created_at timestamptz not null,
    updated_at timestamptz not null,
    erased_at timestamptz,
    constraint ck_an_body check (
        (erased_at is null and btrim(body) <> '' and char_length(body) <= 2000)
        or (erased_at is not null and body = ''))
);

create index idx_an_application on application_notes (application_id, created_at);

alter table application_notes enable row level security;
