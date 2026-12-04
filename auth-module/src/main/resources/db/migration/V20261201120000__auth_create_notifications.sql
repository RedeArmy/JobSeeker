-- ADR-0022: copia del correo de la cuenta, preferencias de aviso y registro de entregas.

-- Copia del correo que tiene Clavaris, para poder escribir a la persona sin depender de que
-- Clavaris responda. Gana la fuente más reciente (`source_occurred_at`); anonimizar la cuenta
-- borra la fila (BR-DATA-05). El CHECK impide espacios y saltos de línea: un salto de línea en un
-- destinatario sería una inyección de cabeceras.
create table account_contacts (
    account_id uuid primary key references accounts (id),
    email text not null,
    email_verified boolean not null,
    source_occurred_at timestamptz not null,
    updated_at timestamptz not null,
    constraint ck_ac_email check (
        char_length(email) between 3 and 320 and email ~ '^[^[:space:]@]+@[^[:space:]@]+$')
);

-- Solo se guarda lo que la persona cambió; sin fila, la categoría está activa.
create table notification_preferences (
    account_id uuid not null references accounts (id),
    category text not null,
    enabled boolean not null,
    updated_at timestamptz not null,
    primary key (account_id, category),
    constraint ck_np_category check (category in ('ACCOUNT', 'INVITATIONS', 'APPLICATIONS'))
);

-- Una entrega por aviso y canal. No guarda dirección ni cuerpo (BR-DATA-01).
create table notification_deliveries (
    notice_id uuid not null references account_notices (id),
    channel text not null,
    status text not null,
    reason text,
    attempts integer not null default 0,
    created_at timestamptz not null,
    updated_at timestamptz not null,
    primary key (notice_id, channel),
    constraint ck_nd_channel check (channel in ('EMAIL')),
    constraint ck_nd_status check (status in ('PENDING', 'SENT', 'SKIPPED')),
    constraint ck_nd_reason check (reason is null or reason ~ '^[A-Z_]{3,30}$')
);
