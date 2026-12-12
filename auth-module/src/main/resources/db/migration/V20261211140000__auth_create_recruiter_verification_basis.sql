-- Por qué un reclutador está verificado, y las vías nuevas de verificación (ADR-0029 enmienda 1,
-- ADR-0024 enmienda 1, tdd/recruiter-verification.md). `accounts.recruiter_verification` sigue siendo
-- el estado que leen los demás módulos; estas tablas explican su causa y guardan lo que cada vía
-- necesita. No hay datos personales salvo la dirección del desafío, que se borra al verificar o vencer.

-- Una fila por cuenta VERIFIED. Una cuenta VERIFIED sin fila (anterior a este cambio) se lee como
-- una verificación de empresa hecha por un operador.
create table recruiter_verifications (
    account_id uuid primary key references accounts (id),
    kind text not null,
    method text not null,
    company_id uuid references companies (id),
    decided_by uuid references accounts (id),
    endorsed_by uuid references accounts (id),
    needs_review boolean not null default false,
    verified_at timestamptz not null,
    constraint ck_rv_kind check (kind in ('COMPANY', 'INDEPENDENT')),
    constraint ck_rv_method check (method in ('OPERATOR', 'CORPORATE_EMAIL', 'ENDORSEMENT', 'INDEPENDENT_OPERATOR')),
    -- Un independiente nunca es de una empresa, y solo un operador lo concede.
    constraint ck_rv_independent check ((kind = 'INDEPENDENT') = (method = 'INDEPENDENT_OPERATOR')
        and (kind <> 'INDEPENDENT' or company_id is null)),
    constraint ck_rv_endorsed check ((method = 'ENDORSEMENT') = (endorsed_by is not null))
);

create index idx_rv_company on recruiter_verifications (company_id);
create index idx_rv_decided_by on recruiter_verifications (decided_by);
create index idx_rv_endorsed_by on recruiter_verifications (endorsed_by);
create index idx_rv_review on recruiter_verifications (verified_at) where needs_review;

-- Los dominios cuyo correo verifica a un reclutador de la empresa; los pone un operador.
create table company_email_domains (
    company_id uuid not null references companies (id),
    domain text not null,
    created_at timestamptz not null,
    primary key (company_id, domain),
    constraint ck_ced_domain check (domain ~ '^[a-z0-9]([a-z0-9-]*[a-z0-9])?(\.[a-z0-9]([a-z0-9-]*[a-z0-9])?)+$'
        and char_length(domain) <= 253)
);

-- Un dominio pertenece a una sola empresa: si dos lo tuvieran, un correo verificaría para ambas.
create unique index uq_ced_domain on company_email_domains (domain);

-- Un desafío por intento de verificar un correo. La dirección se guarda solo hasta enviarlo; el
-- correo lleva el identificador y una firma, no un secreto guardado.
create table recruiter_email_challenges (
    id uuid primary key,
    account_id uuid not null references accounts (id),
    company_id uuid not null references companies (id),
    email_address text,
    status text not null,
    sent_at timestamptz,
    created_at timestamptz not null,
    expires_at timestamptz not null,
    constraint ck_rec_status check (status in ('PENDING', 'CONFIRMED', 'EXPIRED', 'SUPERSEDED')),
    -- La dirección existe solo mientras hace falta para enviar el correo: después de enviarlo, o si el
    -- desafío termina, no queda ningún dato personal en la fila.
    constraint ck_rec_address check ((email_address is not null) = (status = 'PENDING' and sent_at is null))
);

create index idx_rec_account on recruiter_email_challenges (account_id, created_at desc);
create index idx_rec_company on recruiter_email_challenges (company_id);
-- Un solo desafío vigente por cuenta: pedir otro invalida el anterior.
create unique index uq_rec_pending on recruiter_email_challenges (account_id) where status = 'PENDING';

create table recruiter_endorsements (
    endorser_account_id uuid not null references accounts (id),
    endorsed_account_id uuid not null references accounts (id),
    status text not null,
    created_at timestamptz not null,
    revoked_at timestamptz,
    primary key (endorser_account_id, endorsed_account_id),
    constraint ck_re_status check (status in ('ACTIVE', 'REVOKED')),
    constraint ck_re_self check (endorser_account_id <> endorsed_account_id),
    constraint ck_re_revoked check ((status = 'REVOKED') = (revoked_at is not null))
);

create index idx_re_endorsed on recruiter_endorsements (endorsed_account_id);

alter table recruiter_verifications enable row level security;
alter table company_email_domains enable row level security;
alter table recruiter_email_challenges enable row level security;
alter table recruiter_endorsements enable row level security;
