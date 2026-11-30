-- Aceptación de la política de privacidad y los términos (TD-052, tdd/account-lifecycle.md §9):
-- qué versión de cada documento aceptó cada cuenta y cuándo. Es la evidencia de la base del
-- tratamiento, así que solo se insertan filas y nunca se modifican. Sin datos personales: la
-- cuenta es el `sub` de Clavaris, y la fila se conserva tras anonimizar la cuenta.
create table legal_acceptances (
    account_id uuid not null references accounts (id),
    -- `TERMS` o `PRIVACY`: un catálogo cerrado, como el resto de códigos del esquema.
    document text not null,
    -- La versión publicada que se mostró y aceptó (p. ej. `2026-12-01`).
    version text not null,
    accepted_at timestamptz not null,
    primary key (account_id, document, version),
    constraint ck_la_document check (document in ('TERMS', 'PRIVACY')),
    constraint ck_la_version check (btrim(version) <> '' and char_length(version) <= 64)
);
