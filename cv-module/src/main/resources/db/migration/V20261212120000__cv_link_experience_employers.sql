-- Empleador actual (ADR-0035 D3, D4, D19). `company_id` y `client_company_id` los calcula el sistema
-- al comparar el texto con las empresas registradas de `auth` (nombre y alias aprobados, igualdad
-- exacta); no llevan clave foránea porque la empresa es de otro contexto (ADR-0027). La empresa
-- cliente es lo que la persona declara cuando trabaja para un tercero y cuenta como empleador.
--
-- Excepción de squawk `constraint-missing-not-valid`: igual que V20261210100000, la tabla aún no
-- existe en ningún entorno desplegado y no hay filas que escanear ni escrituras que bloquear.
alter table experiences
    add column client_company text,
    add column company_id uuid,
    add column client_company_id uuid,
    -- squawk-ignore constraint-missing-not-valid
    add constraint ck_exp_client_company
        check (client_company is null
               or (btrim(client_company) <> '' and char_length(client_company) <= 200));
