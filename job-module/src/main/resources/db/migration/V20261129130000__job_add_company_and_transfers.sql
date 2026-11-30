-- Traspaso de vacantes al reclutador de respaldo (BR-JOB-24 y 25, tdd/company-backup.md).
-- `company_id` es la empresa activa del reclutador **al crear** la vacante: solo esas son de la
-- empresa y pueden pasar a un colega; las anteriores a su pertenencia son personales y se quedan.
-- Sin clave foránea a `companies` a propósito: es una marca histórica y no debe impedir nada.
alter table job_postings add column company_id uuid;

-- Cada traspaso, para poder devolver los que hizo una eliminación cancelada y para auditar quién
-- tuvo los candidatos de quién. Solo se inserta y se marca como revertido.
create table job_posting_transfers (
    id uuid primary key,
    job_posting_id uuid not null references job_postings (id),
    from_account_id uuid not null references accounts (id),
    to_account_id uuid not null references accounts (id),
    reason text not null,
    transferred_at timestamptz not null,
    reverted_at timestamptz,
    -- ASSIGNED: un operador dio gestor a una vacante de empresa que se había quedado sin él (BR-JOB-27).
    constraint ck_jpt_reason check (reason in ('DELETION', 'LEFT_COMPANY', 'ASSIGNED'))
);

-- La devolución busca los traspasos sin revertir de quien canceló.
create index idx_jpt_from on job_posting_transfers (from_account_id) where reverted_at is null;
