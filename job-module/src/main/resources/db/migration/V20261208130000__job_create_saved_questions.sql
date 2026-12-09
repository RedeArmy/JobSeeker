-- Preguntas guardadas (BR-APPQ-12; data-model.md §4.15.1; TDD de job §10.9, sub-paso 3). Viven en
-- la bolsa de la empresa activa del reclutador o, sin empresa, en su bolsa personal. Son la misma
-- forma que una pregunta de vacante, sin origen: al copiarla, la copia recuerda esta fila.
create table saved_questions (
    id uuid primary key,
    -- La empresa dueña (ADR-0024); nulo es la bolsa personal de `owner_account_id`. Sin clave
    -- foránea: `companies` es de `auth`.
    company_id uuid,
    -- Quien la guardó. Al anonimizar la cuenta se borran sus personales; las de la empresa se
    -- quedan con ella.
    owner_account_id uuid not null references accounts (id),
    question_type text not null,
    prompt text not null,
    required boolean not null default false,
    options jsonb,
    profile_field text,
    field_parameter text,
    mapping_source text,
    version bigint not null default 0,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    -- La misma forma que `application_questions`, con las mismas restricciones.
    constraint ck_svq_type check (question_type in ('TEXT', 'YES_NO', 'NUMBER', 'SINGLE_CHOICE',
        'MULTIPLE_CHOICE')),
    constraint ck_svq_field check (profile_field in ('YEARS_OF_EXPERIENCE', 'SKILL',
        'LANGUAGE_PROFICIENCY', 'ACADEMIC_LEVEL', 'DESIRED_MODALITY', 'PREFERRED_WORK_SCHEDULE',
        'RELOCATION_WILLINGNESS', 'SALARY_EXPECTATION', 'COUNTRY_OF_RESIDENCE', 'WORK_AUTHORIZATION')),
    constraint ck_svq_source check (mapping_source in ('MANUAL', 'AI_SUGGESTED_ACCEPTED')),
    constraint ck_svq_link check ((profile_field is null) = (mapping_source is null)
        and (profile_field is not null or field_parameter is null)),
    -- Cada rama da verdadero o falso, nunca nulo: un CHECK que evalúa a nulo deja pasar la fila.
    constraint ck_svq_options check (
        case when question_type in ('SINGLE_CHOICE', 'MULTIPLE_CHOICE') and profile_field is null
            then case when jsonb_typeof(options) = 'array'
                then jsonb_array_length(options) between 2 and 10
                else false end
            else options is null
        end),
    constraint ck_svq_version check (version >= 0)
);

-- Las dos formas de leer una bolsa: la de una empresa y la personal de una cuenta.
create index idx_svq_company on saved_questions (company_id, created_at) where company_id is not null;
create index idx_svq_personal on saved_questions (owner_account_id, created_at)
    where company_id is null;
-- Para la clave foránea y la exportación de datos: todo lo que guardó una cuenta.
create index idx_svq_owner on saved_questions (owner_account_id);
