-- Valida aparte la restricción de la migración anterior: en otra transacción, la revisión de la tabla
-- no bloquea lecturas ni escrituras (ADR-0027).
alter table candidate_profiles validate constraint ck_cp_availability;
