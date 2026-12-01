-- BR-ACCT-09: cuándo pidió la cuenta la capacidad de reclutador, para que el operador atienda primero
-- a quien lleva más tiempo esperando. Nula en las cuentas que no la pidieron por esta vía.
alter table accounts add column recruiter_requested_at timestamptz;
