-- Respuestas del formulario de postulación (BR-APPQ-02, 05 a 09 y 13; data-model.md §4.16; TDD de
-- ats y tracker §10.6). Cada fila copia la pregunta tal como se hizo: la de la vacante puede
-- cambiar o borrarse después, y `job` regenera sus identificadores al reemplazar el conjunto, así
-- que la respuesta se identifica por su posición y no guarda una referencia a la pregunta.
create table application_answers (
    id uuid primary key,
    application_id uuid not null references applications (id),
    position integer not null,
    question_type text not null,
    question_prompt text not null,
    question_required boolean not null,
    -- Arreglo JSON de textos: las opciones propias o las del catálogo del campo vinculado.
    question_options jsonb,
    profile_field text,
    field_parameter text,
    -- Lista de textos normalizados; nula si una opcional quedó sin responder o tras anonimizar
    -- (BR-DATA-05).
    answer_value jsonb,
    source text not null,
    -- BR-APPQ-06: el candidato confirmó lo prellenado; lo que escribió lo confirma al enviarlo.
    confirmed_by_candidate boolean not null default false,
    answered_at timestamptz not null,
    constraint ck_aa_type check (question_type in ('TEXT', 'YES_NO', 'NUMBER', 'SINGLE_CHOICE',
        'MULTIPLE_CHOICE')),
    constraint ck_aa_source check (source in ('CANDIDATE_PROVIDED', 'AUTO_FILLED_FROM_PROFILE')),
    constraint ck_aa_options check (question_options is null
        or jsonb_typeof(question_options) = 'array'),
    constraint ck_aa_answer check (answer_value is null or jsonb_typeof(answer_value) = 'array'),
    constraint ck_aa_position check (position >= 0),
    constraint uq_aa_position unique (application_id, position)
);
