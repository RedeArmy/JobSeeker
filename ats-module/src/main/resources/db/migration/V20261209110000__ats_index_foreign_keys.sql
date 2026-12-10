-- TD-076: cuatro claves foráneas de `ats` sin un índice que empiece por su columna. Las consultas
-- de invitaciones buscan por vacante, por postulación y por reclutador, y el CV de una postulación
-- se consulta por su archivo; sin índice cada una recorre la tabla entera y, si la fila referenciada
-- cambiara, también lo haría la comprobación de la clave. Las demás claves sin índice del esquema
-- están en `MigrationsIntegrationTest` con su razón.
--
-- Concurrentes porque las tablas ya existen: no bloquean las escrituras mientras se construyen.
-- Flyway ejecuta fuera de transacción una migración que solo tiene sentencias que no la admiten;
-- squawk supone siempre una transacción, de ahí la excepción.
-- squawk-ignore ban-concurrent-index-creation-in-transaction
create index concurrently idx_applications_cv_file on applications (cv_file_id);
-- squawk-ignore ban-concurrent-index-creation-in-transaction
create index concurrently idx_recontact_invitations_application on recontact_invitations (application_id);
-- squawk-ignore ban-concurrent-index-creation-in-transaction
create index concurrently idx_recontact_invitations_job on recontact_invitations (job_posting_id);
-- squawk-ignore ban-concurrent-index-creation-in-transaction
create index concurrently idx_recontact_invitations_recruiter on recontact_invitations (recruiter_account_id);
