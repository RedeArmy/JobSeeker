-- Denuncias de abuso (REQ-P-05, tdd/wave-2-completion.md §7): una vacante o un perfil que alguien
-- considera fraudulento, ofensivo o falso. Las revisa un operador. El objetivo es un identificador
-- opaco sin clave foránea: la tabla es de `auth` y el objetivo vive en `job` o `cv`. Una persona
-- tiene a lo sumo una denuncia abierta por objetivo, y el denunciado nunca sabe quién fue.
create table abuse_reports (
    id uuid primary key,
    reporter_account_id uuid not null references accounts (id),
    target_kind text not null,
    target_id uuid not null,
    reason text not null,
    note text,
    status text not null default 'OPEN',
    created_at timestamptz not null,
    resolved_by_account_id uuid references accounts (id),
    resolution_note text,
    resolved_at timestamptz,
    constraint ck_ar_kind check (target_kind in ('JOB_POSTING', 'PROFILE')),
    constraint ck_ar_reason check (reason in ('FRAUD', 'OFFENSIVE', 'FALSE_DATA', 'OTHER')),
    constraint ck_ar_note check (note is null or char_length(note) <= 500),
    constraint ck_ar_status check (status in ('OPEN', 'DISMISSED', 'ACTIONED')),
    constraint ck_ar_resolution check (
        (status = 'OPEN' and resolved_at is null and resolved_by_account_id is null)
        or (status <> 'OPEN' and resolved_at is not null and resolved_by_account_id is not null)),
    constraint ck_ar_resolution_note check (
        resolution_note is null or char_length(resolution_note) <= 500)
);

-- Una denuncia abierta por persona y objetivo: repetirla no suma, y la base lo impone.
create unique index uq_ar_open on abuse_reports (reporter_account_id, target_kind, target_id)
    where status = 'OPEN';

-- La cola del operador: las abiertas, las más antiguas primero.
create index idx_ar_status on abuse_reports (status, created_at);

alter table abuse_reports enable row level security;
