-- ADR-0033: banderas de funcionalidad. Son de `app` y, como sus demás tablas, no participan en
-- claves foráneas (ADR-0027): la lista de un piloto guarda solo el identificador de la cuenta.
create table feature_flags (
    name text primary key,
    state text not null default 'OFF',
    description text not null,
    updated_at timestamptz not null default now(),
    constraint ck_ff_name check (name ~ '^[a-z0-9][a-z0-9-]{2,59}$'),
    constraint ck_ff_state check (state in ('OFF', 'PILOT', 'ON'))
);

create table feature_flag_accounts (
    flag_name text not null,
    account_id uuid not null,
    added_at timestamptz not null default now(),
    primary key (flag_name, account_id)
);

-- Toda bandera nace apagada; la enciende un operador (tdd/feature-flags.md §4).
insert into feature_flags (name, state, description) values
    ('application-update-notices', 'OFF',
     'Avisos al candidato cuando cambia el estado de una de sus postulaciones');
