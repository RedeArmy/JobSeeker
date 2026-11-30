-- Empresa mínima, pertenencia aprobada por un operador y reclutador de respaldo (ADR-0024,
-- tdd/company-backup.md). Sin datos personales: cuentas por su `sub`, y los avisos solo llevan un
-- código.
create table companies (
    id uuid primary key,
    name text not null,
    created_at timestamptz not null,
    constraint ck_company_name check (btrim(name) <> '' and char_length(name) <= 120)
);

-- Dos solicitudes con el mismo nombre, sin distinguir mayúsculas, son la misma empresa.
create unique index uq_company_name on companies (lower(name));

-- Una solicitud o pertenencia (BR-ACCT-12). Las filas terminadas se conservan como historial.
create table company_memberships (
    id uuid primary key,
    account_id uuid not null references accounts (id),
    -- El nombre pedido; la empresa se crea o se encuentra al aprobar.
    requested_name text not null,
    company_id uuid references companies (id),
    status text not null,
    requested_at timestamptz not null,
    decided_at timestamptz,
    ended_at timestamptz,
    constraint ck_cm_name check (btrim(requested_name) <> '' and char_length(requested_name) <= 120),
    constraint ck_cm_status check (status in ('PENDING', 'ACTIVE', 'ENDED', 'REJECTED')),
    constraint ck_cm_company check (status <> 'ACTIVE' or company_id is not null)
);

-- Una sola solicitud o pertenencia viva por cuenta (BR-ACCT-12).
create unique index uq_cm_live on company_memberships (account_id)
    where status in ('PENDING', 'ACTIVE');
create index idx_cm_company on company_memberships (company_id) where status = 'ACTIVE';

-- Quién respalda a quién (BR-ACCT-13): uno por titular.
create table recruiter_backups (
    owner_account_id uuid primary key references accounts (id),
    backup_account_id uuid not null references accounts (id),
    company_id uuid not null references companies (id),
    status text not null,
    created_at timestamptz not null,
    accepted_at timestamptz,
    constraint ck_rb_status check (status in ('PENDING', 'ACCEPTED')),
    constraint ck_rb_self check (owner_account_id <> backup_account_id),
    constraint ck_rb_accepted check ((status = 'ACCEPTED') = (accepted_at is not null))
);

create index idx_rb_backup on recruiter_backups (backup_account_id);

-- Avisos dentro de la aplicación (BR-ACCT-16); el correo espera a ADR-0022.
create table account_notices (
    id uuid primary key,
    account_id uuid not null references accounts (id),
    notice_type text not null,
    created_at timestamptz not null,
    read_at timestamptz,
    constraint ck_an_type check (notice_type ~ '^[A-Z_]{3,40}$')
);

create index idx_an_account on account_notices (account_id, created_at desc);
