-- Taxonomía de habilidades (ADR-0019, tdd/cv-module.md §10.9). Datos de referencia sin datos personales:
-- ESCO v1.2.1 más habilidades y etiquetas locales. El contenido no viene en la migración: lo carga el
-- comando de importación en cada entorno, que registra versión y hash de cada archivo (control D2).

-- El concepto. Un concepto de ESCO se identifica por su URI; uno local, por una clave estable entre
-- importaciones. Nunca se borra: si una versión nueva de ESCO lo retira queda OBSOLETE, para no romper
-- los enlaces ya hechos (decisión 3).
create table skills (
    id uuid primary key,
    esco_uri text unique,
    local_key text unique,
    source text not null,
    status text not null default 'ACTIVE',
    replaced_by uuid references skills (id),
    updated_at timestamptz not null,
    constraint ck_skills_source check (
        (source = 'ESCO' and esco_uri is not null and local_key is null)
        or (source = 'LOCAL' and local_key is not null and esco_uri is null)),
    constraint ck_skills_status check (status in ('ACTIVE', 'OBSOLETE')),
    constraint ck_skills_uri check (esco_uri is null or esco_uri like 'http://data.europa.eu/esco/skill/%'),
    constraint ck_skills_local_key check (local_key is null or local_key ~ '^[a-z0-9+#-]{1,60}$')
);

-- Las etiquetas por idioma. `label_norm` es la clave de `SkillNames.key` (common), la misma con que
-- `matching` compara: el enlace busca por ella. HIDDEN nunca enlaza (incluye casos más concretos).
create table skill_labels (
    skill_id uuid not null references skills (id),
    language text not null,
    label text not null,
    label_norm text not null,
    kind text not null,
    constraint ck_skill_labels_language check (language ~ '^[a-z]{2}$'),
    constraint ck_skill_labels_label check (btrim(label) <> '' and char_length(label) <= 200),
    constraint ck_skill_labels_norm check (label_norm <> ''),
    constraint ck_skill_labels_kind check (kind in ('PREFERRED', 'ALTERNATIVE', 'HIDDEN', 'LOCAL')),
    -- Una etiqueta se repite entre conceptos (eso la hace ambigua), nunca dentro del mismo con el
    -- mismo idioma y tipo; la llave empieza por `skill_id`, así que también sirve para leer por concepto.
    constraint pk_skill_labels primary key (skill_id, language, label, kind)
);

create index ix_skill_labels_norm on skill_labels (label_norm);

-- Claves que nunca enlazan por etiqueta exacta aunque sean únicas («r», «go»): el riesgo de alias
-- ambiguos del ADR-0019. Las escribe la semilla local que aplica el importador.
create table skill_link_blocklist (
    label_norm text primary key,
    reason text not null,
    constraint ck_slb_norm check (label_norm <> ''),
    constraint ck_slb_reason check (btrim(reason) <> '' and char_length(reason) <= 200)
);

-- Una fila por importación aplicada: versión, hash y filas de cada archivo y hash de la semilla local
-- (control D2). Reimportar lo mismo no añade fila.
create table skill_taxonomy_imports (
    id uuid primary key,
    version text not null,
    files jsonb not null,
    -- Un SHA-256 en hexadecimal mide siempre 64: `char` expresa ese largo fijo, como en `candidate_cv_files`.
    -- squawk-ignore ban-char-field
    local_seed_sha256 char(64) not null,
    concepts integer not null,
    labels integer not null,
    imported_at timestamptz not null,
    constraint ck_sti_version check (version ~ '^v[0-9]+\.[0-9]+(\.[0-9]+)?$'),
    constraint ck_sti_counts check (concepts >= 0 and labels >= 0)
);

create index ix_sti_imported_at on skill_taxonomy_imports (imported_at);

-- El enlace de cada habilidad del candidato: el texto (`raw_name`) no cambia, el enlace va al lado
-- (decisión 4). La tabla `candidate_skills` no tiene enlaces todavía (`skill_id` siempre nulo), así
-- que la clave foránea se valida sin filas que comprobar.
alter table candidate_skills
    add column skill_link_method text,
    add column skill_taxonomy_version text,
    -- squawk-ignore constraint-missing-not-valid
    add constraint ck_cs_skill_link check (
        (skill_id is null and skill_link_method is null and skill_taxonomy_version is null)
        or (skill_id is not null and skill_link_method = 'EXACT_LABEL'
            and skill_taxonomy_version is not null)),
    -- `skills` se crea vacía en esta misma migración y ningún `skill_id` tiene valor: la validación no
    -- tiene filas que comprobar y el bloqueo dura lo que la sentencia.
    -- squawk-ignore adding-foreign-key-constraint, constraint-missing-not-valid
    add constraint fk_cs_skill foreign key (skill_id) references skills (id);
