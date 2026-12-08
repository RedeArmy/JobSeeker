-- El enlace de cada requisito de habilidad a la taxonomía de `cv` (ADR-0019, tdd/job-module.md §10.8).
-- `skill_id` sigue sin clave foránea: `skills` es de `cv` y el ADR-0027 no cruza claves entre
-- contextos; un concepto nunca se borra, así que el enlace no puede quedar colgando.
alter table job_requirements
    add column skill_link_method text,
    add column skill_taxonomy_version text,
    -- Hoy ninguna fila tiene `skill_id`, así que la restricción se cumple sin escanear nada que falle.
    -- squawk-ignore constraint-missing-not-valid
    add constraint ck_jr_skill_link check (
        (skill_id is null and skill_link_method is null and skill_taxonomy_version is null)
        or (requirement_type = 'SKILL' and skill_id is not null
            and skill_link_method = 'EXACT_LABEL' and skill_taxonomy_version is not null));
