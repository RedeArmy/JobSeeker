-- Un vector por experiencia, para contar solo los años relacionados con la vacante (TD-038,
-- tdd/matching-module.md §15). De `matching`, sin clave foránea a `cv`, como `profile_embeddings`; la
-- consistencia la dan el trabajo de la cola y la anonimización, que borra las filas del perfil.
create table experience_embeddings (
    candidate_profile_id uuid not null,
    -- SHA-256 del texto redactado de la experiencia (cargo y descripción, sin fechas): dos experiencias
    -- con el mismo texto comparten fila, y un texto que cambia es otra fila.
    -- squawk-ignore ban-char-field
    content_hash char(64) not null,
    -- Misma dimensión y mismo modelo que el vector del perfil (ADR-0018); sin índice HNSW porque solo se
    -- lee por perfil.
    embedding vector(1024) not null,
    embedding_model text not null,
    computed_at timestamptz not null,
    primary key (candidate_profile_id, content_hash)
);

-- Relleno: un trabajo por perfil vivo con vector, para embeber las experiencias que ya existen sin
-- esperar a que la persona edite su perfil. Si ya tenía uno en la cola, se deja como estaba.
insert into matching_work_queue (id, entity_type, entity_key)
select gen_random_uuid(), 'PROFILE', a.account_id
from profile_embedding_accounts a
join profile_embeddings p on p.candidate_profile_id = a.candidate_profile_id
where a.anonymized_at is null and p.embedding is not null
on conflict (entity_type, entity_key) do nothing;
