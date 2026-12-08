-- Preguntas de postulación de una vacante (BR-APPQ-01 a 03 y 14; data-model.md §4.15; TDD de job
-- §10.9). Hijas del agregado `job_postings`: se reemplazan como conjunto con la versión de la
-- vacante, igual que `eligibility_rules`. La aplicación valida antes de guardar; aquí se repite lo
-- mínimo como última defensa.
create table application_questions (
    id uuid primary key,
    job_posting_id uuid not null references job_postings (id),
    position integer not null,
    -- La carga de archivo llega con el almacén de adjuntos (sub-paso 6): añadirla es ampliar este CHECK.
    question_type text not null,
    prompt text not null,
    required boolean not null default false,
    -- Arreglo JSON de textos: solo en las de opción sin vínculo (las vinculadas usan el catálogo del campo).
    options jsonb,
    profile_field text,
    field_parameter text,
    -- De dónde salió el vínculo (BR-APPQ-04); solo existe si hay vínculo.
    mapping_source text,
    created_at timestamptz not null default now(),
    constraint ck_aq_type check (question_type in ('TEXT', 'YES_NO', 'NUMBER', 'SINGLE_CHOICE',
        'MULTIPLE_CHOICE')),
    constraint ck_aq_field check (profile_field in ('YEARS_OF_EXPERIENCE', 'SKILL',
        'LANGUAGE_PROFICIENCY', 'ACADEMIC_LEVEL', 'DESIRED_MODALITY', 'PREFERRED_WORK_SCHEDULE',
        'RELOCATION_WILLINGNESS', 'SALARY_EXPECTATION', 'COUNTRY_OF_RESIDENCE', 'WORK_AUTHORIZATION')),
    constraint ck_aq_source check (mapping_source in ('MANUAL', 'AI_SUGGESTED_ACCEPTED')),
    constraint ck_aq_link check ((profile_field is null) = (mapping_source is null)
        and (profile_field is not null or field_parameter is null)),
    -- Opciones: de 2 a 10 en las de opción sin vínculo, ninguna en las demás (BR-APPQ-14). Cada rama
    -- da verdadero o falso, nunca nulo: un CHECK que evalúa a nulo deja pasar la fila.
    constraint ck_aq_options check (
        case when question_type in ('SINGLE_CHOICE', 'MULTIPLE_CHOICE') and profile_field is null
            then case when jsonb_typeof(options) = 'array'
                then jsonb_array_length(options) between 2 and 10
                else false end
            else options is null
        end),
    constraint ck_aq_position check (position >= 0),
    constraint uq_aq_position unique (job_posting_id, position)
);
