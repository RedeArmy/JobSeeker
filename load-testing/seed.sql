-- Datos para las pruebas de carga (docs/05-engineering/load-testing.md). SOLO para una base
-- desechable: inserta miles de cuentas de prueba y no se puede deshacer más que borrando la base.
--
-- Volumen de NFR-SCAL-02: :profiles perfiles de candidato descubribles con habilidades y CV, :jobs
-- vacantes publicadas con requisitos, y una vacante de :recruiter con :applicants postulaciones
-- (NFR-PERF-02). Los embeddings no se escriben aquí: se encolan y los calcula el trabajador real de
-- `matching` contra el Ollama falso, así el camino es el de producción salvo el modelo.
--
-- Variables (psql -v): recruiter y candidate son cuentas reales que ya iniciaron sesión una vez.
\set ON_ERROR_STOP on

begin;

create temp table pool (i int, name text) on commit drop;
insert into pool values
    (0, 'Java'), (1, 'Spring Boot'), (2, 'SQL'), (3, 'PostgreSQL'), (4, 'Python'),
    (5, 'JavaScript'), (6, 'React'), (7, 'Docker'), (8, 'Kubernetes'), (9, 'AWS'),
    (10, 'Go'), (11, 'C#'), (12, '.NET'), (13, 'Angular'), (14, 'TypeScript'),
    (15, 'Kotlin'), (16, 'Linux'), (17, 'Git'), (18, 'Scrum'), (19, 'Excel');

create temp table titles (i int, title text) on commit drop;
insert into titles values
    (0, 'Desarrollador backend'), (1, 'Ingeniero de datos'), (2, 'Desarrollador frontend'),
    (3, 'Analista de sistemas'), (4, 'Ingeniero DevOps'), (5, 'Analista de calidad'),
    (6, 'Arquitecto de software'), (7, 'Soporte técnico');

-- ---- candidatos ----

create temp table seed_candidates on commit drop as
select gs as n, gen_random_uuid() as account_id, gen_random_uuid() as pp_id,
       gen_random_uuid() as cp_id, gen_random_uuid() as cv_id
from generate_series(1, :profiles) gs;

insert into accounts (id, is_candidate_enabled, created_at)
select account_id, true, now() - (n % 300) * interval '1 day' from seed_candidates;

-- Versión 1: un perfil guardado empieza en 1 (0 es «sin guardar» y el dominio lo rechaza).
insert into professional_profiles (id, account_id, full_name, headline, version)
select c.pp_id, c.account_id, 'Perfil de carga ' || c.n, t.title, 1
from seed_candidates c join titles t on t.i = c.n % 8;

insert into candidate_profiles (id, account_id, contact_email, discoverable, availability_status,
                                country_of_residence, desired_modality, version)
select cp_id, account_id, 'carga-' || n || '@example.test', true,
       (array['ACTIVELY_LOOKING', 'UNAVAILABLE', 'OPEN'])[1 + n % 3], 'GT',
       (array['REMOTE', 'HYBRID', 'ONSITE'])[1 + n % 3], 1
from seed_candidates;

-- Unas cuatro habilidades por perfil, de una lista común: los requisitos de las vacantes coinciden.
insert into candidate_skills (id, candidate_profile_id, raw_name, proficiency)
select gen_random_uuid(), c.cp_id, p.name, 1 + (c.n + p.i) % 4
from seed_candidates c join pool p on (p.i + c.n) % 5 = 0;

insert into candidate_cv_files (id, candidate_profile_id, object_key, display_name, file_type,
                                size_bytes, sha256, is_current, uploaded_at)
select cv_id, cp_id, 'cv/' || cv_id, 'cv.pdf', 'PDF', 1000,
       md5(cv_id::text) || md5(cp_id::text), true, now()
from seed_candidates;

-- La copia de `matching`: cuenta-perfil, descubrible y el trabajo de embedding pendiente.
insert into profile_embedding_accounts (account_id, candidate_profile_id)
select account_id, cp_id from seed_candidates;
insert into profile_embeddings (candidate_profile_id, discoverable)
select cp_id, true from seed_candidates;
-- El trabajo de un perfil se identifica por la CUENTA (el perfil puede cambiar); el de una vacante,
-- por la vacante.
insert into matching_work_queue (id, entity_type, entity_key)
select gen_random_uuid(), 'PROFILE', account_id from seed_candidates;

-- ---- el candidato real que medirá su puntaje ----

insert into professional_profiles (id, account_id, full_name, headline, version)
values (gen_random_uuid(), :'candidate', 'Candidata de carga', 'Desarrolladora backend', 1);
insert into candidate_profiles (id, account_id, contact_email, discoverable, availability_status,
                                country_of_residence, desired_modality, version)
values (gen_random_uuid(), :'candidate', 'candidata-carga@example.test', true, 'ACTIVELY_LOOKING',
        'GT', 'REMOTE', 1);
insert into candidate_skills (id, candidate_profile_id, raw_name, proficiency)
select gen_random_uuid(), cp.id, s.name, 3
from candidate_profiles cp, (values ('Java'), ('Spring Boot'), ('SQL'), ('Docker')) s(name)
where cp.account_id = :'candidate';
insert into profile_embedding_accounts (account_id, candidate_profile_id)
select account_id, id from candidate_profiles where account_id = :'candidate';
insert into profile_embeddings (candidate_profile_id, discoverable)
select id, true from candidate_profiles where account_id = :'candidate';
insert into matching_work_queue (id, entity_type, entity_key)
values (gen_random_uuid(), 'PROFILE', :'candidate');

-- ---- vacantes de otros reclutadores ----

create temp table seed_recruiters on commit drop as
select gs as n, gen_random_uuid() as id from generate_series(1, 50) gs;

insert into accounts (id, is_recruiter_enabled, recruiter_verification)
select id, true, 'VERIFIED' from seed_recruiters;

create temp table seed_jobs on commit drop as
select gs as n, gen_random_uuid() as id from generate_series(1, :jobs) gs;

insert into job_postings (id, recruiter_account_id, title, description, modality, country, status,
                          published_at, version)
select j.id, r.id, t.title || ' ' || j.n,
       'Buscamos ' || lower(t.title) || ' con experiencia en '
           || (select string_agg(p.name, ', ') from pool p where (p.i + j.n) % 6 = 0) || '.',
       (array['REMOTE', 'HYBRID', 'ONSITE'])[1 + j.n % 3], 'GT', 'PUBLISHED', now(), 3
from seed_jobs j
join seed_recruiters r on r.n = 1 + j.n % 50
join titles t on t.i = j.n % 8;

insert into job_requirements (id, job_posting_id, requirement_type, is_mandatory, position,
                              skill_name, min_level)
select gen_random_uuid(), j.id, 'SKILL', k = 0, k, p.name, 2
from seed_jobs j
cross join generate_series(0, 2) k
join pool p on p.i = (j.n * 3 + k * 7) % 20;

insert into job_embeddings (job_posting_id, published) select id, true from seed_jobs;
insert into matching_work_queue (id, entity_type, entity_key)
select gen_random_uuid(), 'JOB', id from seed_jobs;

-- ---- la vacante del reclutador real, con su pipeline (NFR-PERF-02) ----

create temp table pipeline_job on commit drop as select gen_random_uuid() as id;

insert into job_postings (id, recruiter_account_id, title, description, modality, country, status,
                          published_at, version)
select id, :'recruiter', 'Desarrollador backend (carga)',
       'Vacante de prueba de carga: Java, Spring Boot, SQL y Docker.', 'REMOTE', 'GT',
       'PUBLISHED', now(), 3
from pipeline_job;

insert into job_requirements (id, job_posting_id, requirement_type, is_mandatory, position,
                              skill_name, min_level)
select gen_random_uuid(), pj.id, 'SKILL', s.pos = 0, s.pos, s.name, 2
from pipeline_job pj, (values (0, 'Java'), (1, 'Spring Boot'), (2, 'SQL')) s(pos, name);

insert into job_embeddings (job_posting_id, published) select id, true from pipeline_job;
insert into matching_work_queue (id, entity_type, entity_key)
select gen_random_uuid(), 'JOB', id from pipeline_job;

create temp table seed_applications on commit drop as
select c.n, gen_random_uuid() as id, c.cp_id, c.account_id, c.cv_id,
       (array['NEW', 'REVIEW', 'INTERVIEW', 'OFFER'])[1 + c.n % 4] as stage
from seed_candidates c
where c.n <= :applicants;

insert into applications (id, candidate_profile_id, candidate_account_id, job_posting_id,
                          cv_file_id, status, stage, version, applied_at, updated_at)
select a.id, a.cp_id, a.account_id, pj.id, a.cv_id, 'ACTIVE', a.stage, 1,
       now() - a.n * interval '1 minute', now()
from seed_applications a, pipeline_job pj;

insert into application_status_history (id, application_id, from_status, to_status, from_stage,
                                        to_stage, actor, changed_at)
select gen_random_uuid(), id, null, 'ACTIVE', null, stage, 'CANDIDATE', now()
from seed_applications;

-- ---- exclusiones del descubrimiento (ADR-0035 §2), para medir los sugeridos con ellas ----

create temp table load_company on commit drop as select gen_random_uuid() as id;

insert into companies (id, name, created_at)
select id, 'Empresa de carga', now() from load_company;

insert into company_memberships (id, account_id, requested_name, company_id, status,
                                 requested_at, decided_at)
select gen_random_uuid(), :'recruiter', 'Empresa de carga', id, 'ACTIVE', now(), now()
from load_company;

insert into experiences (id, professional_profile_id, company, title, start_date, company_id)
select gen_random_uuid(), c.pp_id, 'Empresa de carga', 'Desarrollador', date '2022-01-01', k.id
from seed_candidates c, load_company k where c.n % 20 = 0;

insert into candidate_company_exclusions (id, candidate_profile_id, company_name, name_key,
                                          created_at)
select gen_random_uuid(), cp_id, 'Empresa de carga', 'empresa de carga', now()
from seed_candidates where n % 20 = 1;

insert into recruiter_candidate_exclusions (recruiter_account_id, candidate_profile_id, created_at)
select :'recruiter', cp_id, now() from seed_candidates where n % 20 = 2 order by n limit 200;

select id as pipeline_job_id from pipeline_job \gset
commit;

\echo pipeline_job_id :pipeline_job_id
