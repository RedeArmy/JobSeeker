-- Cascada de la eliminación a Clavaris (BR-DATA-06, tdd/account-lifecycle.md §6): cuándo Clavaris
-- confirmó con un 2xx el borrado de la identidad. Es la marca de idempotencia de la cascada (D4):
-- Clavaris responde 403 igual a una cuenta ya borrada que a una ajena, así que el éxito solo se
-- sabe por lo que se registró aquí o por el webhook `account.deleted` (`identity_status`).
alter table accounts add column identity_erased_at timestamptz;

-- Las fechas del ciclo de eliminación van con su estado (BR-DATA-04/05). `not valid` comprueba toda
-- escritura nueva sin recorrer ni bloquear la tabla al añadirla; las filas existentes ya cumplen,
-- porque hasta ahora nada sacaba una cuenta de `ACTIVE`.
alter table accounts add constraint ck_accounts_deletion_dates check (
    (deletion_status <> 'PENDING_DELETION'
        or (deletion_requested_at is not null and scheduled_anonymization_at is not null))
    and (deletion_status <> 'ANONYMIZED' or anonymized_at is not null)
    and (identity_erased_at is null or deletion_status = 'ANONYMIZED')
) not valid;
