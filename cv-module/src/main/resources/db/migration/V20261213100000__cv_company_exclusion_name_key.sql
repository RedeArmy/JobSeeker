-- La clave normalizada del nombre excluido (la misma que la de los alias de `auth`): permite preguntar
-- «quién excluyó a esta empresa» dentro de una consulta. Las filas anteriores quedan con su nombre
-- en minúsculas.
alter table candidate_company_exclusions add column name_key text;

update candidate_company_exclusions set name_key = lower(company_name) where name_key is null;
