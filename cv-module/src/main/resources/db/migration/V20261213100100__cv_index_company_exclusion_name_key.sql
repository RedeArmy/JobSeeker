-- Concurrente porque la tabla ya existe; squawk supone siempre una transacción, de ahí la excepción.
-- squawk-ignore ban-concurrent-index-creation-in-transaction
create index concurrently idx_cce_name_key on candidate_company_exclusions (name_key);
