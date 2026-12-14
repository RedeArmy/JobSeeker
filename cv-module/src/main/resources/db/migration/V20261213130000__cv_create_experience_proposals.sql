-- La experiencia que se propone a quien fue contratado (ADR-0035 D13). Una por postulación: la fila
-- contestada se conserva para que una reentrega del evento no vuelva a preguntar.
create table experience_proposals (
    id uuid primary key,
    account_id uuid not null references accounts (id),
    application_id uuid not null,
    title text not null,
    company text,
    description text not null,
    start_date date not null,
    status text not null,
    created_at timestamptz not null,
    decided_at timestamptz,
    constraint uq_experience_proposal unique (application_id),
    constraint ck_ep_status check (status in ('PENDING', 'CONFIRMED', 'DISMISSED'))
);

create index idx_ep_account on experience_proposals (account_id);

-- TD-066: toda tabla nueva lleva seguridad por fila, sin políticas para los roles de la API.
alter table experience_proposals enable row level security;
