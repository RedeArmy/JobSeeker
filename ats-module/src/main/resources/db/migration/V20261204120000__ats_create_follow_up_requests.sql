-- Solicitudes de información adicional sobre una postulación (BR-FUP-01 a 05, data-model.md §4.17).
-- La pregunta y su respuesta van en la misma fila: cada una es de un solo uso. Responder nunca
-- cambia la postulación (BR-FUP-05), así que no hay clave hacia su estado ni su etapa.
create table application_follow_up_requests (
    id uuid primary key,
    application_id uuid not null references applications (id),
    -- El dueño de la vacante al pedirla (BR-FUP-03); lo comprueba el caso de uso.
    requested_by_account_id uuid not null references accounts (id),
    status text not null default 'PENDING',
    created_at timestamptz not null,
    responded_at timestamptz,
    constraint ck_fur_status check (status in ('PENDING', 'ANSWERED')),
    constraint ck_fur_responded check ((status = 'ANSWERED') = (responded_at is not null))
);

create index idx_fur_application on application_follow_up_requests (application_id, created_at);

create table application_follow_up_items (
    id uuid primary key,
    follow_up_request_id uuid not null references application_follow_up_requests (id),
    position integer not null,
    -- Los tipos de BR-APPQ-01 salvo la carga de archivo, que llega con su almacén.
    type text not null,
    prompt text not null,
    required boolean not null default false,
    options jsonb,
    -- Lista de textos normalizados; nula mientras no se responde o si se dejó vacía.
    answer_value jsonb,
    answered_at timestamptz,
    constraint ck_fui_type check (type in ('TEXT', 'YES_NO', 'NUMBER', 'SINGLE_CHOICE',
        'MULTIPLE_CHOICE')),
    constraint ck_fui_position check (position >= 0),
    constraint ck_fui_options check (options is null or jsonb_typeof(options) = 'array'),
    constraint ck_fui_answer check (answer_value is null or jsonb_typeof(answer_value) = 'array'),
    constraint uq_fui_position unique (follow_up_request_id, position)
);
