-- ADR-0022: una categoría de correo nueva para las alertas de búsquedas guardadas (REQ-C-02), de modo
-- que se puedan apagar sin apagar el resto. La restricción se reemplaza con la lista ampliada.
-- Excepciones de squawk: quitar y volver a poner la restricción es seguro porque la lista solo
-- crece (toda fila existente la sigue cumpliendo) y la tabla es pequeña, una fila por preferencia
-- cambiada; sin `not valid` el bloqueo dura lo que tarda en recorrerla, y todo ocurre en la
-- transacción de Flyway.
alter table "notification_preferences"
    -- squawk-ignore ban-drop-constraint
    drop constraint ck_np_category,
    -- squawk-ignore constraint-missing-not-valid
    add constraint ck_np_category
        check (category in ('ACCOUNT', 'INVITATIONS', 'APPLICATIONS', 'JOB_ALERTS'));
