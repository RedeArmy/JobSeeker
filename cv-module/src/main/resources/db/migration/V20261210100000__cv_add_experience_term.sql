-- El término de un puesto (temporal, contrato temporal o vacacionista). Nulo si es indefinido o sin
-- término declarado. Lo elige la persona; la aplicación pone TEMPORARY si la fecha de fin es futura.
--
-- Excepción de squawk `constraint-missing-not-valid`: la tabla la creó una migración de hace pocos
-- sprints y aún no existe en ningún entorno desplegado, así que no hay filas que escanear ni
-- escrituras que bloquear (la misma razón de V20261124110000).
alter table experiences
    add column term text,
    -- squawk-ignore constraint-missing-not-valid
    add constraint ck_exp_term
        check (term in ('TEMPORARY', 'TEMPORARY_CONTRACT', 'SEASONAL'));
