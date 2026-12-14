-- Jornada y relación de cada puesto (ADR-0035 D50). Opcionales y solo de presentación.
--
-- Excepción de squawk `constraint-missing-not-valid`: la tabla aún no existe en ningún entorno
-- desplegado, así que no hay filas que escanear ni escrituras que bloquear.
alter table experiences
    add column schedule text,
    add column relationship text,
    -- squawk-ignore constraint-missing-not-valid
    add constraint ck_exp_schedule check (schedule in ('FULL_TIME', 'PART_TIME', 'NIGHT')),
    -- squawk-ignore constraint-missing-not-valid
    add constraint ck_exp_relationship
        check (relationship in ('EMPLOYEE', 'FOUNDER', 'SELF_EMPLOYED'));
