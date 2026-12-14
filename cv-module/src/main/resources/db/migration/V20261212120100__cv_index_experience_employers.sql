-- Los enlaces de las experiencias al empleador (V20261212120000). Parciales: la mayoría de las
-- experiencias no apuntan a una empresa registrada.
--
-- Concurrentes porque la tabla ya existe: no bloquean las escrituras mientras se construyen. Flyway
-- ejecuta fuera de transacción una migración que solo tiene sentencias que no la admiten, como
-- esta; squawk supone siempre una transacción, de ahí las excepciones.
-- squawk-ignore ban-concurrent-index-creation-in-transaction
create index concurrently idx_exp_company on experiences (company_id) where company_id is not null;
-- squawk-ignore ban-concurrent-index-creation-in-transaction
create index concurrently idx_exp_client_company on experiences (client_company_id)
    where client_company_id is not null;
