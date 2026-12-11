-- ADR-0022: una categoría de correo nueva para las alertas de búsquedas guardadas (REQ-C-02), de modo
-- que se puedan apagar sin apagar el resto. La restricción se reemplaza con la lista ampliada.
-- Excepciones de squawk: `constraint-missing-not-valid` y `adding-foreign-key-constraint` no aplican,
-- porque la tabla es pequeña (una fila por preferencia cambiada) y el reemplazo es inmediato.
-- El nombre va entre comillas: la prueba de convenciones busca «references» y lo encontraría dentro de
-- «notification_preferences» seguido de una palabra.
alter table "notification_preferences"
    drop constraint ck_np_category,
    -- squawk-ignore constraint-missing-not-valid
    add constraint ck_np_category
        check (category in ('ACCOUNT', 'INVITATIONS', 'APPLICATIONS', 'JOB_ALERTS'));
