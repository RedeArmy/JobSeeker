-- Por qué un puesto tiene término (temporal, contrato temporal o vacacionista). Nulo en un puesto sin
-- término declarado. Lo elige la persona; la aplicación pone TEMPORARY si la fecha de fin es futura.
--
-- Excepción de squawk `constraint-missing-not-valid`: la tabla la creó una migración de hace pocos
-- sprints y aún no existe en ningún entorno desplegado, así que no hay filas que escanear ni
-- escrituras que bloquear (la misma razón de V20261124110000).
alter table experiences
    add column employment_type text,
    -- squawk-ignore constraint-missing-not-valid
    add constraint ck_exp_employment_type
        check (employment_type in ('TEMPORARY', 'TEMPORARY_CONTRACT', 'SEASONAL'));
