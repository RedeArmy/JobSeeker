-- Invitación directa del reclutador (BR-ELIG-09 a 13, data-model.md §4.13): salta todas las reglas
-- de elegibilidad activas para una pareja (candidato, vacante), nunca por regla ni para otra vacante.
-- Se desvía del modelo en dos puntos: el candidato se identifica por su cuenta (lo que llega del
-- token y lo que usan `ats` y el listado) y se guarda además su perfil, el identificador opaco que
-- ve el reclutador, sin clave foránea porque `candidate_profiles` es de `cv` (ADR-0027); y revocar
-- marca `revoked_at` en vez de borrar, para auditar quién saltó qué reglas.
create table candidate_invitations (
    id uuid primary key,
    job_posting_id uuid not null references job_postings (id),
    candidate_account_id uuid not null references accounts (id),
    -- Con él lista y revoca el reclutador, sin depender de que el perfil siga sugerido.
    candidate_profile_id uuid not null,
    -- El dueño de la vacante al invitar (BR-ELIG-11); lo comprueba el caso de uso.
    invited_by_account_id uuid not null references accounts (id),
    created_at timestamptz not null default now(),
    -- Revocar no es retroactivo (BR-ELIG-13): la postulación ya enviada se conserva.
    revoked_at timestamptz,
    constraint ck_ci_revoked check (revoked_at is null or revoked_at >= created_at)
);

-- Una sola invitación vigente por pareja; una revocada no impide volver a invitar.
create unique index uq_ci_active_pair on candidate_invitations (job_posting_id, candidate_account_id)
    where revoked_at is null;
-- «Mis invitaciones» del candidato y el filtro del listado por cuenta.
create index idx_ci_candidate on candidate_invitations (candidate_account_id) where revoked_at is null;
