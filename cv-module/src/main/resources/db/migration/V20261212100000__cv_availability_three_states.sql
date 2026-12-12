-- ADR-0030 enmienda 1, ADR-0035 (D7): la disponibilidad pasa a tres estados que la persona
-- declara. `OPEN_TO_WORK`→`ACTIVELY_LOOKING`, `NOT_LOOKING`→`UNAVAILABLE` y el «sin declarar»
-- (`UNSET`) pasa a `OPEN`, el estado inicial. `UNSET` se conserva solo para lo anonimizado, que
-- `ck_cp_anonymized` ya exige, y para lo que ve quien fue excluido (no se guarda).

-- squawk-ignore ban-drop-constraint
alter table candidate_profiles drop constraint ck_cp_availability;

update candidate_profiles
set availability_status = case availability_status
    when 'OPEN_TO_WORK' then 'ACTIVELY_LOOKING'
    when 'NOT_LOOKING' then 'UNAVAILABLE'
    else 'OPEN'
  end
where anonymized_at is null;

-- squawk-ignore constraint-missing-not-valid
alter table candidate_profiles
  add constraint ck_cp_availability
    check (availability_status in ('ACTIVELY_LOOKING', 'OPEN', 'UNAVAILABLE', 'UNSET'));

alter table candidate_profiles alter column availability_status set default 'OPEN';
