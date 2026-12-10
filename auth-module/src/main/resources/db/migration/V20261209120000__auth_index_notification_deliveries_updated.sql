-- TD-080: la purga de retención borra las entregas cerradas por antigüedad (`updated_at < plazo`).
-- La clave primaria empieza por el aviso, así que no la sirve: sin este índice cada pasada recorrería
-- la tabla entera. Parcial, porque las pendientes nunca se purgan y son pocas.
--
-- Concurrente porque la tabla ya existe: no bloquea las escrituras mientras se construye. Flyway
-- ejecuta fuera de transacción una migración que solo tiene sentencias que no la admiten; squawk
-- supone siempre una transacción, de ahí la excepción.
-- squawk-ignore ban-concurrent-index-creation-in-transaction
create index concurrently idx_nd_closed_updated on notification_deliveries (updated_at)
    where status <> 'PENDING';
