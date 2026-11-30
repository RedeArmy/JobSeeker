-- Volver a invitar a un candidato de un proceso anterior a una vacante de la empresa nueva
-- (BR-VIS-09 a 11, TD-056). Sin datos personales: solo identificadores y el estado. Nada del
-- proceso anterior se copia aquí.
create table recontact_invitations (
    id uuid primary key,
    recruiter_account_id uuid not null references accounts (id),
    candidate_account_id uuid not null references accounts (id),
    job_posting_id uuid not null references job_postings (id),
    status text not null,
    created_at timestamptz not null,
    decided_at timestamptz,
    -- La postulación que nació al aceptar: el proceso nuevo.
    application_id uuid references applications (id),
    constraint ck_ri_status check (status in ('PENDING', 'ACCEPTED', 'DECLINED')),
    constraint ck_ri_decided check ((status = 'PENDING') = (decided_at is null)),
    constraint ck_ri_application check ((status = 'ACCEPTED') = (application_id is not null))
);

-- Una sola invitación por candidato y vacante, la envíe quien la envíe: no se insiste tras un no.
create unique index uq_ri_candidate_job on recontact_invitations (candidate_account_id, job_posting_id);
