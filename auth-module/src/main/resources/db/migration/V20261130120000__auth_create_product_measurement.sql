-- Medición de producto (REQ-P-07, tdd/product-measurement.md). Sin datos personales (BR-DATA-01):
-- identificadores internos, fechas, categorías y puntajes. Sin claves foráneas a `accounts`, como la
-- auditoría: debe sobrevivir a la anonimización de la cuenta (BR-DATA-05).

-- Una fila por cuenta, día (UTC) y categoría de acción: ni la ruta, ni la hora, ni el contenido.
create table account_activity (
    account_id uuid not null,
    day date not null,
    category text not null,
    constraint pk_account_activity primary key (account_id, day, category),
    constraint ck_account_activity_category check (category in
        ('PROFILE', 'CV', 'APPLICATION', 'POSTING', 'PIPELINE', 'INVITATION', 'COMPANY', 'ACCOUNT'))
);

-- SUS y NPS contestados juntos. `account_id` se anula al anonimizar: la respuesta queda sin vínculo.
create table survey_responses (
    id uuid primary key,
    account_id uuid,
    as_candidate boolean not null,
    as_recruiter boolean not null,
    -- Diez valores de 1 a 5: nunca se acercan al límite de smallint.
    -- squawk-ignore prefer-bigint-over-smallint
    sus_answers smallint[] not null,
    sus_score numeric(5, 2) not null,
    -- De 0 a 10, con su restricción.
    -- squawk-ignore prefer-bigint-over-smallint
    nps_score smallint not null,
    answered_at timestamptz not null,
    constraint ck_survey_sus_answers check (cardinality(sus_answers) = 10),
    constraint ck_survey_sus_score check (sus_score between 0 and 100),
    constraint ck_survey_nps_score check (nps_score between 0 and 10)
);

create index idx_survey_responses_account on survey_responses (account_id, answered_at);

create table survey_dismissals (
    account_id uuid primary key,
    dismissed_at timestamptz not null
);
