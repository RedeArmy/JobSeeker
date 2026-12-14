-- Nombres con que la gente declara su empleo, por empresa (ADR-0024 enmienda 1, ADR-0035 D4). La
-- clave es el nombre normalizado (sin mayúsculas, acentos ni formas legales) y se compara por
-- igualdad exacta. El nombre propio de la empresa también es una fila (`own_name`), así que buscar
-- un empleo es una sola consulta. Los alias los aprueba un operador.
create table company_aliases (
    alias_key text primary key,
    company_id uuid not null references companies (id),
    alias text not null,
    own_name boolean not null default false,
    created_at timestamptz not null,
    constraint ck_ca_key check (btrim(alias_key) <> '' and char_length(alias_key) <= 120),
    constraint ck_ca_alias check (btrim(alias) <> '' and char_length(alias) <= 120)
);

-- Una clave es de una sola empresa: si dos la tuvieran, un empleo declarado enlazaría a ambas.
create index idx_ca_company on company_aliases (company_id);

alter table company_aliases enable row level security;

-- Las empresas que ya existen aportan su nombre. Aquí solo se pasa a minúsculas y se juntan
-- espacios: lo que difiera de la clave exacta (acentos, S.A.) lo cubre un alias que añade un
-- operador. Las nuevas se registran con la clave completa al aprobarse.
insert into company_aliases (alias_key, company_id, alias, own_name, created_at)
select lower(regexp_replace(btrim(name), '\s+', ' ', 'g')), id, name, true, created_at
from companies
on conflict (alias_key) do nothing;
