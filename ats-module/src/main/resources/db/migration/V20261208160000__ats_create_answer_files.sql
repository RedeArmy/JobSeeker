-- Archivos que el candidato sube para responder preguntas de archivo (BR-APPQ-01, ADR-0021,
-- data-model.md §4.18, tdd/job-module.md §10.9 sub-paso 6). Se suben antes de enviar el formulario o
-- de responder un follow-up y se vinculan a una sola postulación al usarlos. El contenido está en
-- el almacén; aquí solo la clave aleatoria, de quién es y cómo se muestra.
create table answer_files (
    id uuid primary key,
    -- Quien lo subió; solo él puede usarlo en una respuesta.
    owner_account_id uuid not null references accounts (id),
    object_key text not null,
    -- Nombre saneado con que se muestra y se descarga; puede ser dato personal (BR-DATA-05).
    display_name text not null,
    file_type text not null,
    size_bytes bigint not null,
    -- Hash en hexadecimal minúscula de 64 caracteres; `text` y no `char(64)` por squawk.
    sha256 text not null,
    uploaded_at timestamptz not null,
    -- La postulación a la que se vinculó; nula mientras nadie lo use. Una sola, nunca dos.
    application_id uuid references applications (id),
    attached_at timestamptz,
    -- BR-DATA-05: el titular fue anonimizado y el objeto se pidió borrar; la fila se conserva
    -- para que el reclutador vea «archivo eliminado por el titular».
    erased_at timestamptz,
    constraint uq_af_object_key unique (object_key),
    constraint ck_af_type check (file_type in ('PDF', 'DOCX', 'PNG', 'JPEG')),
    constraint ck_af_size check (size_bytes > 0),
    constraint ck_af_sha256 check (sha256 ~ '^[0-9a-f]{64}$'),
    constraint ck_af_attached check ((application_id is null) = (attached_at is null))
);

-- Los sin usar, por edad (reconciliación) y por dueño (tope de subidas pendientes).
create index idx_af_unattached on answer_files (uploaded_at) where application_id is null;
create index idx_af_owner_unattached on answer_files (owner_account_id)
    where application_id is null;
create index idx_af_application on answer_files (application_id)
    where application_id is not null;

-- Las dos tablas de respuestas aceptan el tipo de archivo. Se crearon en este mismo cambio y no
-- existen en ningún entorno desplegado (TD-A02): no hay filas que escanear.
-- squawk-ignore ban-drop-constraint
alter table application_answers drop constraint ck_aa_type;
-- squawk-ignore constraint-missing-not-valid
alter table application_answers add constraint ck_aa_type check (question_type in ('TEXT',
    'YES_NO', 'NUMBER', 'SINGLE_CHOICE', 'MULTIPLE_CHOICE', 'FILE_UPLOAD'));

-- squawk-ignore ban-drop-constraint
alter table application_follow_up_items drop constraint ck_fui_type;
-- squawk-ignore constraint-missing-not-valid
alter table application_follow_up_items add constraint ck_fui_type check (type in ('TEXT',
    'YES_NO', 'NUMBER', 'SINGLE_CHOICE', 'MULTIPLE_CHOICE', 'FILE_UPLOAD'));
