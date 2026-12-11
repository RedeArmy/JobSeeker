-- Perfiles que un operador retiró de los sugeridos tras una denuncia (REQ-P-05, BR-MOD-03, TD-087).
-- Es una decisión de la plataforma y no una elección de la persona: por eso no vive en
-- `candidate_profiles.discoverable`, que la persona puede volver a activar. Estar aquí hace al
-- perfil no descubrible sin tocar su disponibilidad ni lo que ve su dueño. Solo se agrega: revertirlo
-- no tiene camino todavía (TD-089).
create table candidate_profile_moderation (
    candidate_profile_id uuid primary key references candidate_profiles (id),
    hidden_at timestamptz not null
);

alter table candidate_profile_moderation enable row level security;
