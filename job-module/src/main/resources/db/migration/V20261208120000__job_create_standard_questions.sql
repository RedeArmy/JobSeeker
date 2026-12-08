-- Bolsa de preguntas estándar (BR-APPQ-10; data-model.md §4.15.1; TDD de job §10.9, sub-paso 2).
-- La mantiene la plataforma: nace de esta semilla y los operadores la amplían, editan y retiran.
-- Nunca se borra una pregunta: las vacantes que la copiaron recuerdan su origen (BR-APPQ-11).
create table standard_questions (
    id uuid primary key,
    -- Clave estable de la semilla: una semilla nueva inserta con `on conflict (key) do nothing`
    -- para no pisar lo que editó un operador.
    key text not null,
    category text not null,
    question_type text not null,
    prompt text not null,
    -- Arreglo JSON de textos: solo en las de opción sin vínculo, como en `application_questions`.
    options jsonb,
    -- Sin parámetro: la habilidad, el idioma o el país los completa el reclutador al copiarla.
    profile_field text,
    active boolean not null default true,
    source text not null,
    version bigint not null default 0,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    constraint uq_sq_key unique (key),
    constraint ck_sq_category check (category in ('EXPERIENCE', 'EDUCATION', 'LANGUAGES',
        'LOCATION', 'AVAILABILITY', 'COMPENSATION', 'MOTIVATION', 'OTHER')),
    constraint ck_sq_type check (question_type in ('TEXT', 'YES_NO', 'NUMBER', 'SINGLE_CHOICE',
        'MULTIPLE_CHOICE')),
    constraint ck_sq_field check (profile_field in ('YEARS_OF_EXPERIENCE', 'SKILL',
        'LANGUAGE_PROFICIENCY', 'ACADEMIC_LEVEL', 'DESIRED_MODALITY', 'PREFERRED_WORK_SCHEDULE',
        'RELOCATION_WILLINGNESS', 'SALARY_EXPECTATION', 'COUNTRY_OF_RESIDENCE', 'WORK_AUTHORIZATION')),
    constraint ck_sq_source check (source in ('SEED', 'OPERATOR')),
    -- Cada rama da verdadero o falso, nunca nulo: un CHECK que evalúa a nulo deja pasar la fila.
    constraint ck_sq_options check (
        case when question_type in ('SINGLE_CHOICE', 'MULTIPLE_CHOICE') and profile_field is null
            then case when jsonb_typeof(options) = 'array'
                then jsonb_array_length(options) between 2 and 10
                else false end
            else options is null
        end),
    constraint ck_sq_version check (version >= 0)
);

-- La semilla inicial. Las vinculadas se prellenan desde el perfil (BR-APPQ-05); su tipo es el que
-- fija el campo (BR-APPQ-14). Ninguna pregunta sobre edad, género ni categorías protegidas.
insert into standard_questions (id, key, category, question_type, prompt, options, profile_field, source)
values
    (gen_random_uuid(), 'years-of-experience', 'EXPERIENCE', 'NUMBER',
     '¿Cuántos años de experiencia tienes en un puesto similar?', null, 'YEARS_OF_EXPERIENCE', 'SEED'),
    (gen_random_uuid(), 'skill-experience', 'EXPERIENCE', 'YES_NO',
     '¿Has trabajado con la habilidad que pide la vacante?', null, 'SKILL', 'SEED'),
    (gen_random_uuid(), 'academic-level', 'EDUCATION', 'SINGLE_CHOICE',
     '¿Cuál es tu nivel académico más alto terminado?', null, 'ACADEMIC_LEVEL', 'SEED'),
    (gen_random_uuid(), 'language-level', 'LANGUAGES', 'SINGLE_CHOICE',
     '¿Qué nivel tienes en el idioma que pide la vacante?', null, 'LANGUAGE_PROFICIENCY', 'SEED'),
    (gen_random_uuid(), 'country-of-residence', 'LOCATION', 'SINGLE_CHOICE',
     '¿En qué país vives?', null, 'COUNTRY_OF_RESIDENCE', 'SEED'),
    (gen_random_uuid(), 'work-authorization', 'LOCATION', 'YES_NO',
     '¿Tienes autorización para trabajar en el país de esta vacante?', null, 'WORK_AUTHORIZATION',
     'SEED'),
    (gen_random_uuid(), 'relocation', 'LOCATION', 'YES_NO',
     '¿Te cambiarías de ciudad o de país por este puesto?', null, 'RELOCATION_WILLINGNESS', 'SEED'),
    (gen_random_uuid(), 'work-modality', 'LOCATION', 'MULTIPLE_CHOICE',
     '¿En qué modalidad te gustaría trabajar?', null, 'DESIRED_MODALITY', 'SEED'),
    (gen_random_uuid(), 'work-schedule', 'AVAILABILITY', 'SINGLE_CHOICE',
     '¿Qué jornada prefieres?', null, 'PREFERRED_WORK_SCHEDULE', 'SEED'),
    (gen_random_uuid(), 'start-date', 'AVAILABILITY', 'SINGLE_CHOICE',
     '¿Cuándo podrías empezar?',
     '["De inmediato", "En dos semanas", "En un mes", "En más de un mes"]', null, 'SEED'),
    (gen_random_uuid(), 'salary-expectation', 'COMPENSATION', 'NUMBER',
     '¿Cuál es tu expectativa salarial?', null, 'SALARY_EXPECTATION', 'SEED'),
    (gen_random_uuid(), 'motivation', 'MOTIVATION', 'TEXT',
     '¿Por qué te interesa este puesto?', null, null, 'SEED'),
    (gen_random_uuid(), 'portfolio', 'OTHER', 'TEXT',
     'Si tienes un portafolio o un perfil profesional en línea, compártenos el enlace.', null, null,
     'SEED')
on conflict (key) do nothing;

-- De qué bolsa se copió cada pregunta de una vacante (BR-APPQ-11). Sin clave foránea: la copia es
-- de la vacante y sigue aunque la pregunta de la bolsa se retire; `SAVED` llega con el sub-paso 3.
--
-- Excepción de squawk (constraint-missing-not-valid), y es segura: `application_questions` la creó
-- la migración anterior de esta misma entrega y aún no existe en ningún entorno desplegado, así que
-- no hay filas que escanear ni escrituras que bloquear.
alter table application_questions
    add column origin_kind text,
    add column origin_id uuid,
    -- squawk-ignore constraint-missing-not-valid
    add constraint ck_aq_origin check (origin_kind in ('STANDARD', 'SAVED')
        and origin_id is not null or origin_kind is null and origin_id is null);
