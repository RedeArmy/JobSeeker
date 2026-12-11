# Data Model
## Sistema Inteligente de Análisis de Compatibilidad CV-Vacante con CRM de Postulaciones

| Campo | Valor |
|---|---|
| **Estado** | 🟡 En revisión |
| **Versión** | 1.6 — preguntas de postulación y sus bolsas (TDD de `job` §10.9, diseño): §4.15, nueva §4.15.1, §4.16 y §6; 1.5 — taxonomía de habilidades (ADR-0019, TDD de `cv` §10.9): nueva §4.12.1, enlace en `candidate_skills` y `job_requirements`; 1.4 — reglas de elegibilidad e invitaciones construidas (TDD de `job` §10.6): §4.11, §4.13 y preguntas abiertas de §6; 1.3 — vectores en tablas propias de `matching` (TDD de `matching`, D1): §3, §4.4, §4.6, nueva §4.7.1, §5 y §5.1; 1.2 — perfil de candidato (TDD de `cv`, 23-nov-2026): moneda y periodo del salario, `candidate_skills`, versión de los agregados, catálogos cerrados; 1.1 — embeddings versionados (ADR-0018): §3, §4.4, §4.6, §4.7, §5 y nueva §5.1 |
| **Fecha** | Agosto 2026 · actualizado en noviembre 2026 |
| **Documentos relacionados** | Domain Model, Business Rules, Integration Design, ADR-0018 |

---

## 1. Propósito del documento

Traducir el modelo de dominio (`domain-model.md`) a un modelo de datos relacional concreto: diagrama entidad-relación y diccionario de datos. Este documento es la referencia para escribir las migraciones Flyway — nunca al revés; el esquema de base de datos no se modifica manualmente en ningún ambiente.

## 2. Estrategia de migración

- **Flyway** es la única fuente de verdad del esquema, aplicado de forma idéntica en Docker local y en Supabase (producción).
- Cada cambio de esquema es una migración versionada por marca de tiempo (`V<yyyyMMddHHmmss>__<modulo>_<descripcion>.sql`), nunca una edición manual de tabla existente. Cada módulo guarda las suyas en su `db/migration` y es dueño solo de las tablas de su contexto; una sola instancia de Flyway en `app` las aplica (ADR-0027, aprobado el 20-nov-2026).
- Estrategia de rollback: **solo hacia adelante** — despliegue de la versión anterior de la aplicación y, si el esquema ya cambió, una migración que lo corrige; los cambios incompatibles van en fases expandir/contraer (ADR-0027). No hay migraciones `undo` (Flyway Community no las ejecuta; ver `roadmap-and-release-plan.md` §5).
- Extensión requerida en PostgreSQL: `pgvector` (ADR-0002), habilitada en `V1__enable_extensions.sql` del módulo `app`, antes que cualquier tabla: las tablas de vectores de `matching` (§4.7.1) la necesitan, y `V1` es de `app` para que ninguna migración de un módulo dependa del orden de otro.

## 3. Diagrama entidad-relación

```mermaid
erDiagram
    ACCOUNTS ||--o| PROFESSIONAL_PROFILES : "tiene (candidato y/o reclutador habilitado)"
    ACCOUNTS ||--o| CANDIDATE_PROFILES : "tiene (si is_candidate_enabled)"
    ACCOUNTS ||--o| RECRUITER_PROFILES : "tiene (si is_recruiter_enabled)"
    ACCOUNTS ||--o{ RECRUITER_TEMPLATES : "administra (si is_recruiter_enabled)"
    ACCOUNTS ||--o{ JOB_POSTINGS : "publica (si is_recruiter_enabled)"
    PROFESSIONAL_PROFILES ||--o{ EXPERIENCES : contiene
    PROFESSIONAL_PROFILES ||--o{ EDUCATION_ENTRIES : contiene
    PROFESSIONAL_PROFILES ||--o{ CERTIFICATIONS : contiene
    PROFESSIONAL_PROFILES ||--o{ PROJECTS : contiene
    CANDIDATE_PROFILES ||--o{ CANDIDATE_SKILLS : contiene
    JOB_POSTINGS ||--o{ JOB_REQUIREMENTS : contiene
    CANDIDATE_PROFILES ||--o{ APPLICATIONS : postula
    JOB_POSTINGS ||--o{ APPLICATIONS : recibe
    CANDIDATE_PROFILES ||--o{ COMPATIBILITY_SCORES : es_evaluado
    JOB_POSTINGS ||--o{ COMPATIBILITY_SCORES : evalua_contra
    APPLICATIONS |o--o| COMPATIBILITY_SCORES : "referencia score vigente"
    APPLICATIONS ||--o{ APPLICATION_STATUS_HISTORY : registra
    RECRUITER_TEMPLATES ||--o{ BRANDED_CV_EXPORTS : genera
    CANDIDATE_PROFILES ||--o{ CANDIDATE_AVAILABILITY_EXCLUSIONS : excluye
    ACCOUNTS ||--o{ CANDIDATE_AVAILABILITY_EXCLUSIONS : "es excluido en (cualquier rol)"
    JOB_POSTINGS ||--o{ ELIGIBILITY_RULES : define
    CANDIDATE_PROFILES ||--o{ CANDIDATE_WORK_AUTHORIZATIONS : declara
    CANDIDATE_PROFILES ||--o{ CANDIDATE_LANGUAGES : declara
    JOB_POSTINGS ||--o{ CANDIDATE_INVITATIONS : invita_pese_a_excepcion
    CANDIDATE_PROFILES ||--o{ CANDIDATE_INVITATIONS : es_invitado_en
    ACCOUNTS ||--o{ CANDIDATE_INVITATIONS : "invita (reclutador propietario)"
    JOB_POSTINGS ||--o{ JOB_POSTING_SCHEDULED_TRANSITIONS : programa
    JOB_POSTINGS ||--o{ APPLICATION_QUESTIONS : configura
    APPLICATIONS ||--o{ APPLICATION_ANSWERS : responde
    APPLICATION_QUESTIONS ||--o{ APPLICATION_ANSWERS : es_respondida_en
    STANDARD_QUESTIONS |o--o{ APPLICATION_QUESTIONS : se_copia_a
    SAVED_QUESTIONS |o--o{ APPLICATION_QUESTIONS : se_copia_a
    APPLICATIONS ||--o{ APPLICATION_FOLLOW_UP_REQUESTS : recibe_solicitud_de
    ACCOUNTS ||--o{ APPLICATION_FOLLOW_UP_REQUESTS : "solicita (reclutador propietario)"
    APPLICATION_FOLLOW_UP_REQUESTS ||--o{ APPLICATION_FOLLOW_UP_ITEMS : contiene

    ACCOUNTS {
        uuid id PK "= sub de Clavaris"
        boolean is_candidate_enabled
        boolean is_recruiter_enabled
        string deletion_status
        timestamptz deletion_requested_at
        timestamptz scheduled_anonymization_at
        timestamptz anonymized_at
        timestamptz created_at
    }
    PROFESSIONAL_PROFILES {
        uuid id PK
        uuid account_id FK
        string full_name
        string headline
        text bio
        string profile_photo_key
        string profile_photo_type
        bigint version
        timestamptz updated_at
    }
    CANDIDATE_PROFILES {
        uuid id PK
        uuid account_id FK
        string contact_email
        string contact_phone
        text raw_cv_text
        boolean discoverable
        string availability_status
        string country_of_residence
        string desired_modality
        string preferred_work_schedule
        boolean relocation_willingness
        numeric salary_expectation_min
        numeric salary_expectation_max
        string salary_currency
        string salary_period
        bigint version
        timestamptz updated_at
    }
    RECRUITER_PROFILES {
        uuid id PK
        uuid account_id FK
        string company_name
        jsonb specialization_areas
        timestamptz created_at
    }
    EXPERIENCES {
        uuid id PK
        uuid professional_profile_id FK
        string company
        string title
        date start_date
        date end_date
        text description
    }
    EDUCATION_ENTRIES {
        uuid id PK
        uuid professional_profile_id FK
        string institution
        string degree
        string level
        date completion_date
    }
    CERTIFICATIONS {
        uuid id PK
        uuid professional_profile_id FK
        string name
        string issuing_organization
        date issue_date
        date expiration_date
        string credential_url
    }
    PROJECTS {
        uuid id PK
        uuid professional_profile_id FK
        string name
        text description
        string type
        string role
        date start_date
        date end_date
        string url
    }
    PROFILE_EMBEDDINGS {
        uuid candidate_profile_id PK "sin FK: la tabla es de otro contexto"
        boolean discoverable "copia, la mantiene el evento de cv"
        vector embedding "vector(1024), dimension del modelo vigente"
        string embedding_model
        int embedding_dim
        string embedding_content_hash
        boolean embedding_truncated
        timestamptz embedding_computed_at
    }
    JOB_EMBEDDINGS {
        uuid job_posting_id PK "sin FK: la tabla es de otro contexto"
        boolean published "copia, la mantienen los eventos de job"
        vector embedding "vector(1024), dimension del modelo vigente"
        string embedding_model
        int embedding_dim
        string embedding_content_hash
        boolean embedding_truncated
        timestamptz embedding_computed_at
    }
    CANDIDATE_SKILLS {
        uuid id PK
        uuid candidate_profile_id FK
        uuid skill_id FK "enlace a skills (ADR-0019)"
        string skill_link_method
        string skill_taxonomy_version
        string raw_name
        int proficiency
        string source
    }
    JOB_POSTINGS {
        uuid id PK
        uuid recruiter_account_id FK
        string title
        text description
        string modality
        string country
        numeric salary_min
        numeric salary_max
        string salary_currency
        string salary_period
        string status
        boolean accepting_applications
        string recruiting_stage
        timestamptz created_at
        timestamptz published_at
        timestamptz closed_at
        timestamptz archived_at
        timestamptz deleted_at
    }
    JOB_REQUIREMENTS {
        uuid id PK
        uuid job_posting_id FK
        string requirement_type
        string value
        boolean is_mandatory
    }
    APPLICATIONS {
        uuid id PK
        uuid candidate_profile_id FK
        uuid job_posting_id FK
        string status
        timestamptz applied_at
    }
    APPLICATION_STATUS_HISTORY {
        uuid id PK
        uuid application_id FK
        string previous_status
        string new_status
        timestamptz changed_at
    }
    COMPATIBILITY_SCORES {
        uuid id PK
        uuid cv_profile_id FK
        uuid job_posting_id FK
        numeric overall_score
        jsonb breakdown
        string algorithm_version
        timestamptz computed_at
    }
    RECRUITER_TEMPLATES {
        uuid id PK
        uuid recruiter_account_id FK
        string name
        jsonb branding_config
        timestamptz created_at
    }
    BRANDED_CV_EXPORTS {
        uuid id PK
        uuid recruiter_template_id FK
        uuid candidate_profile_id FK
        timestamptz generated_at
    }
    CANDIDATE_AVAILABILITY_EXCLUSIONS {
        uuid id PK
        uuid candidate_profile_id FK
        uuid excluded_account_id FK
        timestamptz created_at
    }
    ELIGIBILITY_RULES {
        uuid id PK
        uuid job_posting_id FK
        string rule_type
        jsonb criteria
        boolean hide_if_not_eligible
        boolean active
        timestamptz created_at
    }
    CANDIDATE_WORK_AUTHORIZATIONS {
        uuid id PK
        uuid candidate_profile_id FK
        string country
    }
    CANDIDATE_LANGUAGES {
        uuid id PK
        uuid candidate_profile_id FK
        string language
        string proficiency
    }
    CANDIDATE_INVITATIONS {
        uuid id PK
        uuid job_posting_id FK
        uuid candidate_profile_id FK
        uuid invited_by_account_id FK
        timestamptz created_at
    }
    JOB_POSTING_SCHEDULED_TRANSITIONS {
        uuid id PK
        uuid job_posting_id FK
        string from_status
        string to_status
        timestamptz scheduled_at
        string state
        timestamptz created_at
        timestamptz executed_at
    }
    APPLICATION_QUESTIONS {
        uuid id PK
        uuid job_posting_id FK
        string type
        text prompt
        boolean required
        jsonb options
        string profile_field_mapping
        string mapping_parameter
        string mapping_source
        string origin_kind
        uuid origin_id
        int position
        timestamptz created_at
    }
    STANDARD_QUESTIONS {
        uuid id PK
        string key
        string category
        string type
        text prompt
        jsonb options
        string profile_field_mapping
        boolean active
        string origin
        bigint version
    }
    SAVED_QUESTIONS {
        uuid id PK
        uuid company_id
        uuid owner_account_id
        string type
        text prompt
        boolean required
        jsonb options
        string profile_field_mapping
        string mapping_parameter
        bigint version
    }
    APPLICATION_ANSWERS {
        uuid id PK
        uuid application_id FK
        uuid application_question_id
        text question_prompt
        string question_type
        jsonb question_options
        string profile_field_mapping
        int position
        jsonb answer_value
        string source
        boolean confirmed_by_candidate
        timestamptz answered_at
    }
    APPLICATION_FOLLOW_UP_REQUESTS {
        uuid id PK
        uuid application_id FK
        uuid requested_by_account_id FK
        string status
        timestamptz created_at
        timestamptz responded_at
    }
    APPLICATION_FOLLOW_UP_ITEMS {
        uuid id PK
        uuid follow_up_request_id FK
        string type
        text prompt
        boolean required
        jsonb options
        int position
        jsonb answer_value
        timestamptz answered_at
    }
```

## 4. Diccionario de datos

### 4.1 `accounts` (contexto `auth`)

| Columna | Tipo | Restricciones | Descripción |
|---|---|---|---|
| id | uuid | PK | Identificador de cuenta — **es** el `sub` del token emitido por Clavaris, no un id generado localmente; JobSeeker nunca asigna su propio identificador de cuenta |
| is_candidate_enabled | boolean | NOT NULL DEFAULT false | Capacidad de candidato habilitada (BR-ACCT-01) — flag de negocio propio de JobSeeker, no un concepto de Clavaris |
| is_recruiter_enabled | boolean | NOT NULL DEFAULT false | Capacidad de reclutador habilitada (BR-ACCT-01); condición para publicar vacantes (BR-JOB-01) |
| deletion_status | text | NOT NULL DEFAULT 'ACTIVE', CHECK IN ('ACTIVE','PENDING_DELETION','ANONYMIZED') | Ciclo de vida de eliminación de cuenta (`domain-model.md` §4.2, ADR-0013) |
| deletion_requested_at | timestamptz | NULL | Momento de la solicitud de eliminación (BR-DATA-04) |
| scheduled_anonymization_at | timestamptz | NULL | `deletion_requested_at + accountDeletionGracePeriodDays`; el batch de anonimización recorre por esta columna vencida, mismo patrón que `job_postings.closed_at` (BR-JOB-06) |
| anonymized_at | timestamptz | NULL | Momento en que se ejecutó la anonimización (BR-DATA-05) — su presencia marca el estado terminal, análogo a `job_postings.deleted_at` |
| identity_erased_at | timestamptz | NULL; solo con `deletion_status = 'ANONYMIZED'` | Cuándo Clavaris confirmó con un 2xx el borrado de la identidad (BR-DATA-06); marca de idempotencia de la cascada (`tdd/account-lifecycle.md` D4). Un `CHECK` exige además que las fechas anteriores acompañen a su estado |
| created_at | timestamptz | NOT NULL DEFAULT now() | Auditoría de creación — creada la primera vez que Clavaris notifica (o JobSeeker consulta) una identidad nueva |
| recruiter_verification | text | NOT NULL DEFAULT 'UNVERIFIED', CHECK IN ('UNVERIFIED','VERIFIED','SUSPENDED') | Confianza en la cuenta como reclutadora (BR-ACCT-10, REQ-R-10). Solo tiene sentido con `is_recruiter_enabled`; la escribe `auth` y la consulta `job` por su caso de uso. Decide cuántas vacantes se publican (BR-JOB-22) |

CHECK `(is_candidate_enabled OR is_recruiter_enabled)` — toda cuenta debe tener al menos una capacidad activa; ninguna cuenta existe sin rol.

**Esta tabla es un espejo local, no la fuente de identidad.** `email`, `password_hash`, sesiones y tokens ya **no** viven aquí — pertenecen exclusivamente a Clavaris (repositorio separado). La identidad y las capacidades se resuelven con el token de Clavaris en cada petición.

**Copia del correo (`account_contacts`, contexto `auth`, ADR-0022, 1-dic-2026).** Enmienda a lo anterior, decidida por el responsable para poder escribir a la persona aunque Clavaris no responda: `account_id` (PK y FK → `accounts.id`), `email`, `email_verified`, `source_occurred_at` y `updated_at`. **Clavaris sigue siendo la fuente**; la copia se escribe en cada inicio de sesión (reclamaciones `email` y `email_verified` del `id_token`) y con el webhook `account.email_changed`, y gana la fuente más reciente. Un `CHECK` impide espacios y saltos de línea (inyección de cabeceras). Se borra al anonimizar la cuenta (BR-DATA-05) y sale en la exportación de datos. `accounts` sigue sin correo.

**Preferencias y entregas de correo (contexto `auth`, ADR-0022).** `notification_preferences` (`account_id`, `category` ∈ `ACCOUNT`, `INVITATIONS`, `APPLICATIONS`, `enabled`; solo lo que la persona cambió) y `notification_deliveries` (`notice_id` → `account_notices.id`, `channel` = `EMAIL`, `status` ∈ `PENDING`, `SENT`, `SKIPPED`, `reason`, `attempts`; sin dirección ni cuerpo). Detalle en `tdd/notifications.md`.

**`legal_acceptances` (contexto `auth`, TD-052).** Qué versión de los términos (`TERMS`) y de la política de privacidad (`PRIVACY`) aceptó cada cuenta y cuándo: `account_id` (FK → `accounts.id`), `document`, `version`, `accepted_at`, con clave primaria por las tres primeras. Solo se insertan filas, sin datos personales, y se conservan tras anonimizar la cuenta porque son la evidencia de la base del tratamiento.

**Empresa y respaldo (contexto `auth`, ADR-0024).** `companies` (nombre único sin distinguir mayúsculas), `company_memberships` (solicitud o pertenencia; una viva por cuenta), `recruiter_backups` (uno por titular, `PENDING` o `ACCEPTED`) y `account_notices` (avisos sin datos personales). En `job`, `job_postings.company_id` guarda la empresa del reclutador al crear la vacante y `job_posting_transfers` cada traspaso (al respaldo o asignado por un operador). En `ats`, `recontact_invitations` guarda las invitaciones a candidatos de procesos anteriores, sin datos personales. Detalle en `tdd/company-backup.md`.

### 4.2 `professional_profiles` (contexto `cv`)

| Columna | Tipo | Restricciones | Descripción |
|---|---|---|---|
| id | uuid | PK | Identificador del perfil profesional |
| account_id | uuid | FK → accounts.id, UNIQUE | Núcleo compartido 1:1 con la cuenta (BR-ACCT-02); existe independientemente de cuántas capacidades tenga habilitadas |
| full_name | varchar | NOT NULL | Nombre completo (antes vivía en `candidate_profiles`, ahora compartido — ADR-0008) |
| headline | varchar | NULL | Titular profesional (p. ej. "Senior Backend Engineer", "Tech Recruiter @ Acme") |
| bio | text | NULL | Biografía / "acerca de" |
| profile_photo_key | text | NULL, `CHECK` `^photo/[0-9a-f-]{36}$` | Clave de la foto en el almacén (ADR-0021); sustituye a `profile_photo_url`, que nunca se usó. La sirve la aplicación, no una URL externa (`tdd/cv-module.md` §10.8) |
| profile_photo_type | text | NULL, `PNG` o `JPEG` | Tipo de la foto re-codificada; un `CHECK` exige que clave y tipo estén los dos o ninguno |
| version | bigint | NOT NULL DEFAULT 0 | Bloqueo optimista: dos ediciones simultáneas no se pisan, la segunda recibe `409 STALE_STATE`. Editar una fila hija incrementa la versión de la raíz (`tdd/cv-module.md` §5) |
| updated_at | timestamptz | NOT NULL DEFAULT now() | Fecha de la última edición. El recálculo del score lo dispara el **evento** `ProfileUpdatedEvent` por la bandeja de salida (ADR-0016), no esta columna, y solo si la cuenta tiene capacidad de candidato habilitada (BR-MATCH-03, BR-ACCT-06) |

**Anonimización (BR-DATA-05, ADR-0013):** al ejecutarse `AnonymizeExpiredAccountDeletionsUseCase`, `full_name` → placeholder genérico ("Candidato eliminado"), `bio`/`headline`/`profile_photo_key`/`profile_photo_type` → `NULL` (y el objeto de la foto se borra del almacén por la bandeja, ADR-0021 §6). Las filas hijas (`experiences`, `education_entries`, `certifications`, `projects`) se eliminan físicamente — a diferencia de `Application`/`CompatibilityScore`, no hay un tercero con interés legítimo en conservar el detalle de la experiencia laboral de alguien que pidió ser olvidado. `anonymized_at` (nulo mientras el perfil está vivo, migración `V20261124110000`) marca el estado terminal y hace idempotente el proceso; la aplicación trata un perfil con `anonymized_at` como inexistente, y una restricción `CHECK` impide que conserve titular, biografía o foto. Cada anonimización incrementa `version`.

### 4.3 `experiences`, `education_entries`, `certifications`, `projects` (contexto `cv`, hijas de `professional_profiles`)

| Columna | Tipo | Restricciones | Descripción |
|---|---|---|---|
| experiences.id | uuid | PK | Identificador |
| experiences.professional_profile_id | uuid | FK → professional_profiles.id | Perfil profesional dueño (ADR-0008) — antes referenciaba `candidate_profiles.id` |
| experiences.company / title / start_date / end_date / description / term | — | `end_date` NULL = experiencia actual; puede ser futura (puesto con término). `term` NULL o `TEMPORARY`, `TEMPORARY_CONTRACT`, `SEASONAL`; `start_date` nunca futura | Historial laboral, compartido por cualquier capacidad de la cuenta |
| education_entries.id | uuid | PK | Identificador |
| education_entries.professional_profile_id | uuid | FK → professional_profiles.id | Perfil profesional dueño — antes referenciaba `candidate_profiles.id` |
| education_entries.institution / degree / completion_date | — | | Formación académica |
| education_entries.level | varchar | NULL, CHECK IN ('SECONDARY','TECHNICAL','BACHELOR','POSTGRAD_SPECIALIZATION','MASTERS','DOCTORATE') | Nivel académico normalizado, distinto de `degree` (texto libre). El nivel más alto declarado es el valor evaluado por reglas de elegibilidad `ACADEMIC_LEVEL` (BR-ELIG-01) — se agrega normalizado porque `degree` no es un valor confiable contra el que comparar un umbral |
| certifications.id | uuid | PK | Identificador |
| certifications.professional_profile_id | uuid | FK → professional_profiles.id | Perfil profesional dueño |
| certifications.name | varchar | NOT NULL | Nombre de la certificación |
| certifications.issuing_organization | varchar | NOT NULL | Entidad emisora |
| certifications.issue_date | date | NULL | Fecha de emisión |
| certifications.expiration_date | date | NULL | Fecha de expiración — `NULL` si no expira |
| certifications.credential_url | varchar | NULL | Enlace de verificación de la credencial |
| projects.id | uuid | PK | Identificador |
| projects.professional_profile_id | uuid | FK → professional_profiles.id | Perfil profesional dueño |
| projects.name / description | — | NOT NULL el nombre | Proyecto realizado |
| projects.type | varchar | NOT NULL, CHECK IN ('WORK','PERSONAL') | Distingue proyecto laboral de personal, tal como lo pidió el negocio |
| projects.role | varchar | NULL | Rol desempeñado en el proyecto |
| projects.start_date / end_date | date | `end_date` NULL = en curso | Vigencia del proyecto |
| projects.url | varchar | NULL | Enlace al proyecto (repositorio, demo, portafolio) |

### 4.4 `candidate_profiles` (contexto `cv`)

| Columna | Tipo | Restricciones | Descripción |
|---|---|---|---|
| id | uuid | PK | Identificador del perfil |
| account_id | uuid | FK → accounts.id, UNIQUE | Un perfil de candidato por cuenta, solo si `is_candidate_enabled` (BR-ACCT-01); requiere que exista `professional_profiles` para la misma cuenta |
| contact_email | varchar | NOT NULL | Contacto para postulación (BR-CAND-01) — puede diferir del email de acceso de la cuenta |
| contact_phone | varchar | NULL | Contacto opcional adicional |
| raw_cv_text | text | NULL | Texto extraído del CV cargado, insumo para embeddings |
| discoverable | boolean | NOT NULL DEFAULT true | **Fuente de verdad** de la descubribilidad; `matching` guarda una copia en `profile_embeddings` que mantiene el evento `CandidateDiscoverabilityChanged` (§4.7.1). Controla si el perfil es elegible para sugerencia de candidatos a reclutadores sin postulación previa (BR-VIS-04); opt-out del candidato (BR-DATA-03) |
| availability_status | varchar | NOT NULL DEFAULT 'UNSET', CHECK IN ('OPEN_TO_WORK','NOT_LOOKING','UNSET') | Señal de intención de cambio (BR-CAND-04); prioriza el orden de sugerencia (BR-MATCH-07) pero nunca es input del cálculo de `overall_score` |
| country_of_residence | varchar | NULL | País del candidato, evaluado por reglas de elegibilidad de tipo `COUNTRY_OF_RESIDENCE` (BR-ELIG-01) |
| desired_modality | varchar | NULL, CHECK IN ('REMOTE','HYBRID','ONSITE') | Modalidad de trabajo buscada por el candidato, evaluada por reglas de tipo `MODALITY` |
| preferred_work_schedule | varchar | NULL, CHECK IN ('FULL_TIME','PART_TIME','WEEKENDS') | Jornada/disponibilidad preferida, evaluada por reglas de tipo `AVAILABILITY_SCHEDULE` |
| relocation_willingness | boolean | NOT NULL DEFAULT false | Disposición del candidato a reubicarse, evaluada por reglas de tipo `RELOCATION_WILLINGNESS` |
| salary_expectation_min / salary_expectation_max | numeric | NULL, CHECK (min <= max) | Rango de expectativa salarial del candidato, evaluado por reglas de tipo `SALARY_EXPECTATION`. Un solo valor se guarda con `min = max` |
| salary_currency | char(3) | NULL, CHECK (~ '^[A-Z]{3}$') | Moneda ISO 4217 del rango (BR-CAND-07). Obligatoria si hay `min` o `max`, y viceversa: la restricción `ck_cp_salary_complete` exige que moneda, periodo y al menos un importe estén todos presentes o todos ausentes |
| salary_period | varchar | NULL, CHECK IN ('MONTH','YEAR') | Periodo al que se refiere el importe; sin él «3 000» no se puede comparar con una vacante anual (BR-MATCH-10) |
| version | bigint | NOT NULL DEFAULT 0 | Bloqueo optimista, igual que en `professional_profiles` (§4.2) |
| updated_at | timestamptz | NOT NULL DEFAULT now() | Fecha de la última edición. El recálculo (BR-MATCH-03) lo dispara el **evento** `ProfileUpdatedEvent` por la bandeja de salida (ADR-0016), no esta columna |

> Nota: **los vectores ya no viven aquí**: el embedding del perfil lo calcula y guarda `matching` en `profile_embeddings` (§4.7.1) y este contexto no tiene columnas de embedding. `full_name` ya no vive aquí — se lee de `professional_profiles` vía `account_id` (BR-ACCT-02/06, ADR-0008). `country_of_residence`, `desired_modality`, `preferred_work_schedule`, `relocation_willingness` y `salary_expectation_min/max` son datos de **elegibilidad** (BR-ELIG-01), evaluados por `EligibilityRule` — nunca son input directo de `compatibility_scores.overall_score` (BR-ELIG-06), aunque se solapen conceptualmente con dimensiones del scoring ponderado (ubicación/modalidad, salario) que sí son input del score (ver pregunta abierta en `domain-model.md` §8 sobre si es el mismo dato leído por ambos módulos o una proyección propia de `job`).

**Restricción de coherencia:** `ck_cp_salary_complete` (moneda, periodo y al menos un importe: todos o ninguno), la única de esta tabla. Toda restricción nueva sobre una tabla con filas se añade con `NOT VALID` y se valida después (ADR-0027, squawk).

**Anonimización (BR-DATA-05, ADR-0013):** `contact_email`/`contact_phone`/`raw_cv_text` → `NULL`; el vector del perfil lo borra `matching` al recibir `AccountAnonymized` (§4.7.1); `discoverable` → `false` (forzado, para que un perfil anonimizado nunca vuelva a aparecer en sugerencias); `salary_expectation_*`, `salary_currency` y `salary_period` → `NULL` y `availability_status` → `UNSET` (revisión 24-nov-2026: son los datos más sensibles de la fila y nada los lee tras anonimizar); se conservan solo `country_of_residence`, `desired_modality`, `preferred_work_schedule` y `relocation_willingness`, que son gruesos y no permiten reidentificar a nadie por sí solos. `candidate_work_authorizations`, `candidate_languages` y `candidate_skills` se eliminan físicamente (mismo criterio que las tablas hijas de `professional_profiles`). `anonymized_at` marca el estado terminal; `contact_email` pasa a admitir nulo **solo** con `anonymized_at`, y una restricción `CHECK` exige que un perfil anonimizado no tenga contacto, expectativa salarial ni disponibilidad declarada, ni sea descubrible, y que uno vivo sí tenga correo.

### 4.4.1 `candidate_cv_files` (contexto `cv`)

Versiones del CV cargado (ADR-0021, `tdd/cv-module.md` §10.7, M8). El archivo vive en el almacén S3; aquí solo su referencia. Una fila por versión que nunca se reescribe: la postulación guarda la versión con que se envió.

| Columna | Tipo | Restricciones | Descripción |
|---|---|---|---|
| id | uuid | PK | Identificador de la versión |
| candidate_profile_id | uuid | FK → candidate_profiles.id | Perfil dueño |
| object_key | text | UNIQUE, NULL, CHECK `cv/{uuid}` | Clave aleatoria del almacén; nula tras el borrado físico |
| display_name | text | NULL, CHECK longitud ≤ 100 | Nombre saneado con la extensión del tipo detectado; dato personal, nulo al anonimizar |
| file_type | text | NOT NULL, CHECK IN ('PDF','DOCX') | Tipo detectado por el contenido |
| size_bytes | integer | NOT NULL, CHECK > 0 | Tamaño |
| sha256 | char(64) | NOT NULL | Huella; subir el mismo archivo que el vigente no crea otra versión |
| is_current | boolean | NOT NULL | Una sola vigente por perfil (índice único parcial `uq_ccf_current`) |
| uploaded_at | timestamptz | NOT NULL | Cuándo se subió |
| deleted_at | timestamptz | NULL | Al anonimizar |

**Restricciones de coherencia:** una versión borrada no conserva clave ni nombre y no es la vigente (`ck_ccf_deleted`); una viva los tiene (`ck_ccf_live`).

**Anonimización (BR-DATA-05, ADR-0021 §6):** `object_key` y `display_name` a nulo, `is_current` a falso y `deleted_at` fijado, y en la misma transacción el evento `storage.file_deletion_requested` con las claves, cuyo consumidor borra los objetos del almacén. La fila se conserva porque una postulación puede referenciarla.

### 4.5 `recruiter_profiles` (contexto `cv`)

Construida el 11-dic-2026 (`tdd/cv-module.md` §10.10).

| Columna | Tipo | Restricciones | Descripción |
|---|---|---|---|
| id | uuid | PK | Identificador del perfil de reclutador (interno; hacia afuera se usa el del perfil profesional) |
| account_id | uuid | FK → accounts.id, UNIQUE | Un perfil de reclutador por cuenta; la fila se crea al guardar, y sin ella empresa y especialización están vacías |
| company_name | text | NULL, CHECK ≤ 120 | Empresa o agencia que representa (opcional, texto libre) |
| specialization_areas | jsonb | NOT NULL DEFAULT '[]', CHECK arreglo de a lo sumo 8 | Áreas de especialización (BR-ACCT-07); el dominio acota cada texto a 40 caracteres y sin repetirse |
| version | bigint | NOT NULL, CHECK ≥ 1 | Bloqueo optimista |
| created_at, updated_at | timestamptz | NOT NULL | Auditoría |

Deliberadamente **no** incluye ninguna columna de búsqueda de empleo (`discoverable`, disponibilidad, elegibilidad, salario...) — BR-ACCT-07. Lo que otras personas ven de un reclutador (BR-ACCT-08) es esta fila más el perfil profesional compartido (nombre, titular, biografía, foto, experiencia y formación), nunca contacto, certificaciones ni proyectos.

**Exportación y anonimización:** la fila entra en la exportación de datos de la persona (REQ-C-05). `company_name` se conserva al anonimizar, como dice BR-DATA-05 para información de la empresa; lo que identifica a la persona es el perfil profesional, que sí se anonimiza, y desde ese momento el perfil público deja de encontrarse.

### 4.6 `job_postings` (contexto `job`)

| Columna | Tipo | Restricciones | Descripción |
|---|---|---|---|
| id | uuid | PK | Identificador de vacante |
| recruiter_account_id | uuid | FK → accounts.id | Reclutador propietario (BR-JOB-01) |
| title | varchar | NOT NULL | Título de la vacante (BR-JOB-02) |
| description | text | NOT NULL | Descripción (BR-JOB-02) |
| modality | varchar | NULL | Presencial/remoto/híbrido |
| country | varchar | NULL | País donde se ubica la vacante; base por defecto para evaluar reglas de elegibilidad de tipo `WORK_AUTHORIZATION` cuando la regla no especifica un país distinto en `criteria` |
| salary_min / salary_max | numeric | NULL, CHECK (min <= max) | Rango salarial (dimensión de matching) |
| salary_currency | char(3) | NULL, CHECK (~ '^[A-Z]{3}$') | Moneda ISO 4217 del rango (BR-JOB-21). Obligatoria si hay `salary_min` o `salary_max`, y viceversa: la restricción `ck_jp_salary_complete` exige que moneda, periodo y al menos un importe estén todos presentes o todos ausentes |
| salary_period | varchar | NULL, CHECK IN ('MONTH','YEAR') | Periodo del importe; sin él un importe no se puede comparar con la expectativa del candidato (BR-MATCH-10) |
| status | varchar | NOT NULL DEFAULT 'DRAFT', CHECK IN ('DRAFT','PUBLISHED','CLOSED','ARCHIVED','DELETED') | Máquina de estados del ciclo de vida (BR-JOB-03, BR-JOB-06 a 11; ver diagrama en `domain-model.md` §4.1). Reemplaza el modelo binario `OPEN`/`CLOSED` original |
| accepting_applications | boolean | NOT NULL DEFAULT true | Pausa reversible de recepción de nuevas postulaciones, independiente de `status` (BR-JOB-10); solo tiene efecto mientras `status = 'PUBLISHED'` |
| recruiting_stage | varchar | NOT NULL DEFAULT 'HIRING', CHECK IN ('HIRING','REVIEWING') | Etapa de reclutamiento por vacante, independiente de `accepting_applications` (BR-JOB-04); `REVIEWING` pausa nueva sugerencia de candidatos (BR-MATCH-08); sin efecto salvo `status = 'PUBLISHED'` |
| created_at | timestamptz | NOT NULL DEFAULT now() | Auditoría de creación (estado `DRAFT`) |
| published_at | timestamptz | NULL | Momento de la transición `DRAFT → PUBLISHED` |
| closed_at | timestamptz | NULL | Momento del cierre más reciente (`PUBLISHED → CLOSED`); base para calcular el vencimiento del archivado automático (`closed_at + archivalDelayDays`, BR-JOB-06). Se limpia (`NULL`) si la vacante se reabre (BR-JOB-07) |
| archived_at | timestamptz | NULL | Momento del archivado automático (`CLOSED → ARCHIVED`, BR-JOB-06) |
| deleted_at | timestamptz | NULL | Momento del soft-delete (`ARCHIVED → DELETED`, BR-JOB-09; también `DRAFT → DELETED` al descartar un borrador); su presencia es el tombstone — la fila nunca se borra físicamente. La restricción `ck_jp_deleted_at` obliga a que `status = 'DELETED'` y `deleted_at` aparezcan juntos |
| version | bigint | NOT NULL DEFAULT 1, CHECK (>= 1) | Bloqueo optimista y *compare-and-set* de toda edición y transición (`tdd/job-module.md` §5, J1); sube con cada cambio, incluidos los requisitos y los ejes `accepting_applications` y `recruiting_stage` |
| updated_at | timestamptz | NOT NULL DEFAULT now() | Última modificación |

El estado y sus marcas de tiempo son coherentes por restricción: publicada, cerrada o archivada exigen `published_at`, y cerrada exige `closed_at` (`ck_jp_published_at`, `ck_jp_closed_at`).

#### 4.6.1 `job_requirements` (contexto `job`)

Requisitos estructurados de la vacante (BR-JOB-02), hijos del agregado `JobPosting`: se leen y reemplazan siempre con él. Cada tipo usa sus propias columnas, con un `CHECK` por tipo y otro que prohíbe columnas de un tipo ajeno; el modelo genérico `ruleType`/`criteria` del ADR-0007 es de las reglas de elegibilidad, no de esto (`tdd/job-module.md` §10.1).

| Columna | Tipo | Restricciones | Descripción |
|---|---|---|---|
| id | uuid | PK | Identificador |
| job_posting_id | uuid | FK → job_postings.id | Vacante dueña |
| requirement_type | text | NOT NULL, CHECK IN ('SKILL','EDUCATION','EXPERIENCE_YEARS','LANGUAGE') | Tipo |
| is_mandatory | boolean | NOT NULL DEFAULT false | Obligatorio o deseable |
| position | integer | NOT NULL, ≥ 0, UNIQUE con `job_posting_id` | Orden en que el reclutador los escribió |
| skill_name | text | SKILL: NOT NULL, ≤ 100 | Nombre tal como lo escribió el reclutador; es lo que compara el puntaje (TD-038) |
| skill_id | uuid | NULL, **sin FK** (`skills` es de `cv`, ADR-0027) | Concepto de la taxonomía enlazado por `cv` (ADR-0019); los conceptos nunca se borran |
| skill_link_method | text | NULL; CHECK `ck_jr_skill_link` | `EXACT_LABEL`; va junto con `skill_id` y la versión, solo en requisitos `SKILL` |
| skill_taxonomy_version | text | NULL; CHECK `ck_jr_skill_link` | Versión de ESCO con que se enlazó |
| min_level | integer | SKILL: NULL o 1 a 4 | Nivel mínimo de la habilidad |
| education_level | text | EDUCATION: NOT NULL | Nivel académico mínimo (misma escala que `cv`) |
| min_years | integer | EXPERIENCE_YEARS: 1 a 60 | Años mínimos |
| language | text | LANGUAGE: ISO 639-1, 2 letras | Idioma |
| min_proficiency | text | LANGUAGE: A1 a C2 o NATIVE | Nivel mínimo |

### 4.7 `compatibility_scores` (contexto `matching`)

| Columna | Tipo | Restricciones | Descripción |
|---|---|---|---|
| id | uuid | PK | Identificador del score calculado |
| cv_profile_id | uuid | FK → candidate_profiles.id | Perfil evaluado — **no** requiere que exista una fila correspondiente en `applications` (BR-MATCH-06); un score puede existir solo para fines de sugerencia |
| job_posting_id | uuid | FK → job_postings.id | Vacante evaluada |
| overall_score | numeric(5,2) | NOT NULL, CHECK 0-100 | Score final (0-100%) |
| breakdown | jsonb | NOT NULL | Desglose explicable por dimensión (BR-MATCH-02) — estructura: `{"skills": {...}, "experience": {...}, "education": {...}, "location": {...}, "salary": {...}, "soft_skills": {...}}` |
| algorithm_version | varchar | NOT NULL | Versión del algoritmo que produjo este score (BR-MATCH-04). Se construye como `{código}+{embeddingModel}+{weightsHash}` (`AlgorithmVersion`, LLD §2.1): cambiar de modelo de embeddings, de pesos o de calibración **cambia la versión**, de modo que un score viejo nunca se reutiliza ni se compara con uno nuevo como si fuera equivalente |
| computed_at | timestamptz | NOT NULL DEFAULT now() | Momento del cálculo; un nuevo cálculo inserta una nueva fila en vez de sobrescribir, preservando histórico auditable |

> Nota: se modela como **histórico append-only** (una fila nueva por recálculo) en vez de UPDATE in-place, para que BR-MATCH-04 ("versionado para auditar y comparar precisión entre iteraciones") sea consultable directamente sin tabla de auditoría paralela. La aplicación consulta siempre la fila con `computed_at` más reciente por par `(cv_profile_id, job_posting_id)` como score vigente.

### 4.7.1 `profile_embeddings` y `job_embeddings` (contexto `matching`)

Los vectores los calcula y guarda `matching` (caso de uso `embedentity`), así que son **suyos**: cada contexto es dueño de sus tablas (ADR-0027) y `cv` y `job` no cargan columnas que no escriben. Antes vivían en `candidate_profiles` y `job_postings`; se movieron porque el escritor era otro módulo.

| Columna | Tipo | Restricciones | Descripción |
|---|---|---|---|
| candidate_profile_id / job_posting_id | uuid | PK, **sin FK** | Identificador de la entidad dueña, en otro contexto. No hay clave foránea entre contextos aquí: la consistencia la dan los eventos y la anonimización, y se evita que una tabla de `cv` o de `job` dependa de `matching` |
| discoverable (solo `profile_embeddings`) | boolean | NOT NULL DEFAULT false | **Copia** de `candidate_profiles.discoverable` (BR-DATA-03), necesaria porque el índice HNSW parcial solo puede nombrar columnas de su propia tabla. Se fija al calcular el vector y la mantiene `CandidateDiscoverabilityChanged`. El valor por defecto es `false`: ante la duda, el perfil **no** es descubrible |
| published (solo `job_embeddings`) | boolean | NOT NULL DEFAULT false | **Copia** de `job_postings.status = 'PUBLISHED'`, por la misma razón; la mantienen los eventos de ciclo de vida de `job` |
| recruiting_stage (solo `job_embeddings`) | text | NOT NULL DEFAULT 'HIRING', CHECK IN ('HIRING','REVIEWING') | **Copia** de `job_postings.recruiting_stage` (BR-JOB-04): una vacante en `REVIEWING` deja de generar sugeridos de candidatos (BR-MATCH-08) y esa decisión se toma en `matching` sin leer `job`. La mantienen los eventos de `job`; no cambia el vector ni `published` |
| embedding | vector(1024) | NULL | Embedding de la representación canónica (`02-hld-system-design.md` §4.3), con el modelo vigente de ADR-0018. La dimensión es **fija por columna** (necesaria para el índice HNSW): 1024 con el valor provisional `qwen3-embedding:0.6b`; un cambio de modelo sigue el procedimiento de §5.1 |
| embedding_model | text | NULL | Modelo que produjo el vector; forma parte de `algorithm_version` (BR-MATCH-04) |
| embedding_dim | integer | NULL | Dimensión declarada; debe coincidir con `vector_dims(embedding)` |
| embedding_content_hash | char(64) | NULL | SHA-256 de la representación canónica embebida; si no cambia, **no se vuelve a llamar a Ollama** (BR-MATCH-03) |
| embedding_truncated | boolean | NOT NULL DEFAULT false | `true` si el texto excedió el contexto y se aplicó una estrategia de reducción registrada (ADR-0018, `truncate=false`) |
| embedding_computed_at | timestamptz | NULL | Momento del cálculo; mide el retraso de frescura (NFR-PERF-07) |
| updated_at | timestamptz | NOT NULL DEFAULT now() | Última escritura de la fila |

**Restricciones `ck_pe_embedding_complete` y `ck_je_embedding_complete`:** el bloque `embedding*` es **todo o nada**: o `embedding`, `embedding_model`, `embedding_dim`, `embedding_content_hash` y `embedding_computed_at` son todas `NULL`, o están todas presentes con `embedding_dim = vector_dims(embedding)`. Así un vector nunca queda sin saber con qué modelo se calculó.

**Quién mantiene las copias.** `embedentity` fija `discoverable` o `published` desde la lectura de `cv` o `job` al crear la fila, y los consumidores de `CandidateDiscoverabilityChanged` y de los eventos de `job` las actualizan después. Mientras una copia no se haya fijado vale `false`: el perfil no aparece en sugerencias y la vacante no se puntúa, que es el lado seguro del error.

**Anonimización (BR-DATA-05):** al recibir `AccountAnonymized`, `matching` anula **todo** el bloque `embedding*` a la vez (la restricción lo exige) y fuerza `discoverable = false`. Nunca se borra la fila, para que una repetición del evento sea idempotente.

**Tablas de apoyo del ciclo de vida (`matching`, 24-nov-2026).** `profile_embedding_accounts(account_id PK, candidate_profile_id UNIQUE NULL, anonymized_at)` liga la cuenta con su perfil dentro de `matching`, porque los eventos de `cv` traen la cuenta pero los vectores se indexan por perfil, y una vez anonimizado el perfil `cv` ya no puede decir cuál era. `anonymized_at` es una **lápida**: se pone aunque `matching` no conociera la cuenta, y toda escritura de un vector o de `discoverable` comprueba en su propia sentencia que no exista, así que un cálculo en curso no puede dejar nada de una cuenta anonimizada. `matching_work_queue(id, entity_type, entity_key, not_before, generation, locked_until, attempts, status)` es la cola de cálculo de perfiles **y de vacantes** (`entity_type` `PROFILE` o `JOB`; la clave es la cuenta o el identificador de la vacante): una fila única por `(entity_type, entity_key)` agrupa las ediciones, `generation` sube con cada petición para que no se pierda la que llega mientras el trabajo corre, y se reclama con arrendamiento como la bandeja (ADR-0016). Ninguna guarda datos personales: la clave es el identificador de la cuenta.

**`profile_view_log` (`matching`, 25-nov-2026).** `profile_view_log(id PK, viewer_account_id, candidate_profile_id, job_posting_id, context, viewed_at)` registra cada perfil mostrado por los sugeridos (REQ-R-11): es lo que cuenta la cuota de perfiles únicos por ventana de 24 h y lo que permite reconstruir qué vio quién (T-N1). Sin claves foráneas, como `audit_log`, para sobrevivir a la anonimización (BR-DATA-05) y a la baja de la vacante (BR-JOB-09); solo identificadores opacos (BR-DATA-01). Índice `(viewer_account_id, viewed_at)`. La cuota se cuenta aquí y no en Redis para que la fuente sea una sola y atómica con el registro; retención de 90 días (configurable y siempre mayor que la ventana de la cuota), purgada a diario por tandas con el índice `(viewed_at)` (TD-035, `tdd/matching-module.md` §10.6).

**Persistencia del puntaje (`matching`, 25-nov-2026, TD-036; ADR-0031 aprobado).** `compatibility_scores_current(candidate_profile_id, job_posting_id, overall, completeness, calibrated, algorithm_version, breakdown jsonb, reason, computed_at, anonymized_at)`, clave `(candidato, vacante)` con *upsert*, solo para pares con motivo (`SUGGESTED`, `CANDIDATE_VIEW`, `APPLIED`; el más fuerte se conserva); `compatibility_score_snapshots` con las fotos (`APPLIED`, `STAGE_CHANGED`, `VERSION_CHANGED`, `SAMPLE`; retención de 24 meses); y `application_profile_snapshots` con el perfil canónico al postular (único por `application_id`). Sin claves foráneas. Al anonimizar la cuenta el desglose pasa a `{}` y el texto canónico a `NULL`; se conservan el par, el puntaje y la versión (BR-DATA-05). No hay caché de puntajes en Redis.

**Copias y fotos del score (`matching`, decisión D5 de su TDD, 24-nov-2026).** La copia del perfil canónico que se guarda al postular (`application_profile_snapshots`) contiene texto libre del candidato, que es un dato derivado de la persona: al anonimizar la cuenta, `canonical_text` y `canonical_hash` pasan a `NULL` y la fila se conserva solo como metadato de la postulación. Las fotos del score (`compatibility_score_snapshots`) no guardan texto del candidato —su evidencia se expresa en términos de los requisitos de la vacante—, así que se conservan tal cual: son el historial que BR-DATA-05 manda preservar.

### 4.8 `applications` y `application_status_history` (contexto `ats`; `tracker` las lee por `ats`)

Construidas el 27-nov-2026 (`V20261127130000__ats_create_applications.sql`, `tdd/ats-tracker-modules.md` §7). Sin datos personales: solo identificadores, estados, fechas y un motivo codificado; nombre y contacto se piden a `cv` al mostrar, así que anonimizar no toca estas tablas (BR-DATA-05).

| Columna | Tipo | Restricciones | Descripción |
|---|---|---|---|
| id | uuid | PK | Identificador de la postulación |
| candidate_profile_id | uuid | NOT NULL, FK → candidate_profiles.id | Candidato postulante |
| candidate_account_id | uuid | NOT NULL, FK → accounts.id | La cuenta del candidato, para el tracker y la autorización sin preguntar a `cv` (A4) |
| job_posting_id | uuid | NOT NULL, FK → job_postings.id | Vacante destino |
| cv_file_id | uuid | NOT NULL, FK → candidate_cv_files.id | La versión del CV con que se postuló, no la vigente (ADR-0021 §5) |
| status | text | NOT NULL, CHECK (`ACTIVE`, `HIRED`, `REJECTED`, `WITHDRAWN`) | Si sigue viva (BR-TRACK-02) |
| stage | text | NOT NULL, CHECK (`NEW`, `REVIEW`, `INTERVIEW`, `OFFER`) | Columna pública del tablero (BR-TRACK-03, D1) |
| rejection_reason | text | CHECK catálogo de D5; presente si y solo si `REJECTED` | Motivo interno del descarte; nunca lo ve el candidato |
| version | bigint | NOT NULL, ≥ 1 | Bloqueo optimista de toda transición |
| applied_at | timestamptz | NOT NULL | Fecha de postulación |
| updated_at | timestamptz | NOT NULL, ≥ `applied_at` | Último cambio |

Índice único parcial `uq_app_one_per_job (candidate_profile_id, job_posting_id) WHERE status <> 'WITHDRAWN'`: una sola postulación sin retirar por candidato y vacante (BR-TRACK-01 y BR-TRACK-05). Una descartada o contratada sigue contando, y reabrirla reutiliza la fila (D3); tras retirarse se puede volver a postular (REQ-C-03).

`application_status_history` guarda cada cambio de estado o de columna (BR-TRACK-02, REQ-R-03): `from_status`/`from_stage` (nulos solo en la primera fila), `to_status`, `to_stage`, `actor` (`CANDIDATE`, `RECRUITER`, `SYSTEM`), `rejection_reason` (se conserva aunque reabrir lo quite de la postulación) y `changed_at`. Solo se insertan filas.

### 4.9 `recruiter_templates` y `branded_cv_exports` (extensión `cv`, consumida por `ats`)

Construidas el 11-dic-2026 (`tdd/cv-module.md` §10.11). En lugar de un `jsonb` de marca, la configuración va en columnas con restricciones: cada valor se valida y el estilo del PDF solo puede recibir un color `#rrggbb`.

| Columna | Tipo | Restricciones | Descripción |
|---|---|---|---|
| recruiter_templates.id | uuid | PK | Plantilla de marca |
| recruiter_templates.recruiter_account_id | uuid | FK → accounts.id, índice | Aislamiento por reclutador (BR-CVGEN-01): toda lectura y escritura lleva el dueño |
| recruiter_templates.name | text | NOT NULL, CHECK 1 a 80 | Nombre interno |
| recruiter_templates.display_name | text | NULL, CHECK ≤ 120 | Nombre de empresa que se muestra en el CV |
| recruiter_templates.primary_color, secondary_color | text | NOT NULL, CHECK `^#[0-9a-f]{6}$` | Colores del nombre y de los títulos |
| recruiter_templates.footer | text | NULL, CHECK ≤ 200 | Pie de página de una línea |
| recruiter_templates.logo, logo_type | bytea, text | CHECK ambos o ninguno; ≤ 300 000 bytes; `image/png` o `image/jpeg` | El logo ya reducido y re-codificado; vive en la fila porque es pequeño y derivado |
| recruiter_templates.version, created_at, updated_at | bigint, timestamptz | NOT NULL | Bloqueo optimista y auditoría |
| branded_cv_exports.id | uuid | PK | Una exportación |
| branded_cv_exports.recruiter_template_id | uuid | FK → recruiter_templates.id, `ON DELETE SET NULL` | Plantilla usada; si se borra, la historia queda |
| branded_cv_exports.recruiter_account_id | uuid | FK → accounts.id | Quién exportó |
| branded_cv_exports.candidate_profile_id | uuid | FK → candidate_profiles.id | Candidato cuyos datos se usaron (BR-CVGEN-02: no altera el perfil) |
| branded_cv_exports.include_contact | boolean | NOT NULL | Si el reclutador pidió incluir correo y teléfono (BR-CVGEN-04) |
| branded_cv_exports.created_at | timestamptz | NOT NULL | Cuándo |

Hasta 10 plantillas por reclutador (el repositorio cuenta e inserta bajo un candado de transacción propio de la cuenta). **No se guarda el PDF**: cada exportación se arma al momento con los datos vigentes. **Exportación y anonimización:** las plantillas son del reclutador y entran en su exportación de datos junto con el registro de exportaciones; al anonimizar al candidato las filas de `branded_cv_exports` se conservan como historia del reclutador (BR-DATA-05).

### 4.10 `candidate_availability_exclusions` (contexto `cv`)

| Columna | Tipo | Restricciones | Descripción |
|---|---|---|---|
| id | uuid | PK | Identificador de la exclusión |
| candidate_profile_id | uuid | FK → candidate_profiles.id | Candidato que excluye |
| excluded_account_id | uuid | FK → accounts.id | Cuenta excluida (BR-CAND-05) — **cualquier rol**, reclutador u otro candidato; sin CHECK de rol, la exclusión es por identidad de cuenta, no por rol. Granularidad por cuenta individual, no por empresa (ver pregunta abierta en `domain-model.md` §8) |
| created_at | timestamptz | NOT NULL DEFAULT now() | Auditoría de cuándo se agregó la exclusión |

Restricción de unicidad `(candidate_profile_id, excluded_account_id)` — un candidato excluye a una misma cuenta una sola vez. **Anonimización (BR-DATA-05):** al anonimizar al candidato se eliminan sus filas (es una relación entre personas); si lo anonimizado es la cuenta *excluida*, la fila se conserva, porque no contiene datos de esa persona. Esta tabla **no** tiene relación con `applications` ni con `compatibility_scores` (BR-CAND-06): su único efecto es filtrar la visibilidad de `availability_status` (BR-VIS-06) y el boost de ranking en sugerencias (BR-MATCH-09) — este último únicamente aplica cuando la cuenta excluida actúa como reclutador, dado que la sugerencia (BR-MATCH-06) es un flujo inherentemente impulsado por reclutadores.

### 4.11 `eligibility_rules` (contexto `job`)

| Columna | Tipo | Restricciones | Descripción |
|---|---|---|---|
| id | uuid | PK | Identificador de la regla |
| job_posting_id | uuid | FK → job_postings.id | Vacante dueña de la regla (BR-JOB-05); entidad hija del agregado `JobPosting`, no un agregado propio |
| rule_type | varchar | NOT NULL, CHECK IN ('COUNTRY_OF_RESIDENCE','WORK_AUTHORIZATION','ACADEMIC_LEVEL','YEARS_OF_EXPERIENCE','MODALITY','AVAILABILITY_SCHEDULE','LANGUAGE_PROFICIENCY','RELOCATION_WILLINGNESS','SALARY_EXPECTATION') | Catálogo cerrado de tipos de excepción (BR-ELIG-01); deliberadamente no incluye edad, género ni otras categorías protegidas |
| criteria | jsonb | NOT NULL | Parámetros específicos del tipo de regla — p. ej. `{"allowedCountries":["CO","AR"]}` para `COUNTRY_OF_RESIDENCE`, `{"minYears":3}` para `YEARS_OF_EXPERIENCE`, `{"language":"en","minProficiency":"B2"}` para `LANGUAGE_PROFICIENCY`. Estructura genérica por tipo de regla en vez de columnas dedicadas (ADR-0007) |
| hide_if_not_eligible | boolean | NOT NULL DEFAULT false | Si `true`, oculta la vacante del listado/búsqueda a quien incumple esta regla (BR-ELIG-04); si `false`, solo bloquea el envío de postulación |
| active | boolean | NOT NULL DEFAULT true | Permite desactivar la regla sin eliminarla (BR-ELIG-05) |
| created_at | timestamptz | NOT NULL DEFAULT now() | Auditoría de creación |

> **Construida (4-dic-2026, TDD de `job` §10.6).** Añade `position integer` (orden en la vacante, único por vacante): las reglas se reemplazan como conjunto, igual que `job_requirements`. Los criterios por tipo son: `countries` (lista), `country`, `minLevel`, `minYears`, `modalities` (lista), `schedule`, `language` + `minProficiency`, nada para `RELOCATION_WILLINGNESS`, y `maxAmount` + `currency` + `period` para `SALARY_EXPECTATION`. El índice es parcial sobre `job_posting_id` `WHERE active`.

> Nota: no hay columna `operator` separada — el operador de comparación (pertenece-a-lista, mayor-o-igual-que, rango, etc.) está implícito en la semántica de cada `rule_type` y se interpreta en la capa de aplicación (`job-module`), no en el esquema. Ver pregunta abierta sobre validación de forma de `criteria`.

### 4.12 `candidate_work_authorizations`, `candidate_languages` y `candidate_skills` (contexto `cv`)

| Columna | Tipo | Restricciones | Descripción |
|---|---|---|---|
| candidate_work_authorizations.id | uuid | PK | Identificador |
| candidate_work_authorizations.candidate_profile_id | uuid | FK → candidate_profiles.id | Candidato |
| candidate_work_authorizations.country | varchar | NOT NULL | País donde el candidato declara tener autorización legal para trabajar; evaluado por reglas de tipo `WORK_AUTHORIZATION`. Relación N:M explícita porque un candidato puede tener autorización en más de un país, a diferencia de `country_of_residence` (un solo valor) |
| candidate_languages.id | uuid | PK | Identificador |
| candidate_languages.candidate_profile_id | uuid | FK → candidate_profiles.id | Candidato |
| candidate_languages.language | varchar | NOT NULL | Código de idioma (p. ej. `en`, `es`) |
| candidate_languages.proficiency | varchar | NOT NULL, CHECK IN ('A1','A2','B1','B2','C1','C2','NATIVE') | Nivel de dominio (escala MCER más `NATIVE`); evaluado por reglas de tipo `LANGUAGE_PROFICIENCY`. También es insumo potencial de la dimensión "soft skills/idiomas" del scoring ponderado (BR-MATCH-01), ver pregunta abierta en `domain-model.md` §8 |

Restricción de unicidad `(candidate_profile_id, country)` en `candidate_work_authorizations` y `(candidate_profile_id, language)` en `candidate_languages`.

| Columna | Tipo | Restricciones | Descripción |
|---|---|---|---|
| candidate_skills.id | uuid | PK | Identificador |
| candidate_skills.candidate_profile_id | uuid | FK → candidate_profiles.id | Candidato |
| candidate_skills.raw_name | text | NOT NULL | Nombre de la habilidad tal como la declara el candidato (texto libre en la Ola 1; ADR-0019 sigue sin escribirse) |
| candidate_skills.skill_id | uuid | NULL, FK → skills.id | Concepto de la taxonomía al que enlaza el nombre (ADR-0019, §4.12.1). Solo registro: el puntaje sigue comparando por `raw_name` (TD-038) |
| candidate_skills.skill_link_method | text | NULL; CHECK `ck_cs_skill_link` | `EXACT_LABEL`; los tres campos del enlace van juntos o faltan juntos |
| candidate_skills.skill_taxonomy_version | text | NULL; CHECK `ck_cs_skill_link` | Versión de ESCO con que se enlazó; el re-enlace tras una importación la actualiza |
| candidate_skills.proficiency | smallint | NULL, CHECK BETWEEN 1 AND 4 | Nivel declarado: 1 básico, 2 intermedio, 3 avanzado, 4 experto (el significado vive en la aplicación, no en el esquema) |
| candidate_skills.source | varchar | NOT NULL DEFAULT 'DECLARED', CHECK IN ('DECLARED','PARSED_CONFIRMED') | Origen: escrita por el candidato, o extraída de un CV y confirmada por él (la extracción aún no existe: hoy solo se usa `DECLARED`; `PARSED_CONFIRMED` se conserva para la Ola 3). Nunca se guarda una habilidad extraída sin confirmar (el análisis de CV llega con el ADR-0021) |

Restricción de unicidad: índice único sobre `(candidate_profile_id, lower(btrim(raw_name)))`, para que «Java» y « java » no sean dos habilidades; **no** se añade un índice único sobre `(candidate_profile_id, skill_id)` (revisión 08-dic-2026, a diferencia de lo previsto aquí): «JS» y «JavaScript» enlazan al mismo concepto y ese índice haría fallar el guardado de quien escribe ambas. Definición tomada de `03-lld.md` §4, que ya la había diseñado (hallazgo F4 de la revisión de noviembre) pero nunca llegó a este documento.

**Anonimización (BR-DATA-05):** las habilidades **se eliminan** (revisión 24-nov-2026; antes se conservaban). Mientras son texto libre sin enlace a la taxonomía pueden contener lo que la persona escribió, y conservarlas no sirve a nadie: el perfil anonimizado ya no es descubrible, no tiene embedding y ningún cálculo las lee. El motivo de fondo no es solo el texto libre: un conjunto de habilidades específicas es casi único y, junto con el `account_id` que se conserva para enlazar las postulaciones, funciona como una huella que reidentifica; y conservar un dato que nadie lee carece de finalidad. Si más adelante están enlazadas a la taxonomía (ADR-0019), una estadística agregada se calcularía al anonimizar, no conservando filas por persona.


### 4.12.1 Taxonomía de habilidades: `skills`, `skill_labels`, `skill_link_blocklist` y `skill_taxonomy_imports` (contexto `cv`)

Datos de referencia de ESCO más la semilla local (ADR-0019, TDD de `cv` §10.9). Los carga el comando de importación por entorno; nunca se editan a mano. No tienen datos personales y la exportación de datos de una persona los excluye.

| Columna | Tipo | Restricciones | Descripción |
|---|---|---|---|
| skills.id | uuid | PK | Concepto |
| skills.esco_uri | text | UNIQUE, `http://data.europa.eu/esco/skill/%` | URI de ESCO (`source = 'ESCO'`) |
| skills.local_key | text | UNIQUE, `^[a-z0-9+#-]{1,60}$` | Clave estable de una habilidad local (`source = 'LOCAL'`) |
| skills.source | text | CHECK IN ('ESCO','LOCAL'), con su URI o su clave | Origen; lo local es «versión modificada» y se declara en `/creditos` |
| skills.status | text | CHECK IN ('ACTIVE','OBSOLETE') DEFAULT 'ACTIVE' | Un concepto que ya no viene se retira, nunca se borra |
| skills.replaced_by | uuid | NULL, FK → skills.id | Sucesor, si ESCO lo indica |
| skill_labels.skill_id | uuid | FK → skills.id | Concepto |
| skill_labels.language | text | `^[a-z]{2}$` | Idioma (se importan `es` y `en`) |
| skill_labels.label / label_norm | text | ≤ 200; clave de `SkillNames.key` | Etiqueta y su clave; índice por `label_norm` |
| skill_labels.kind | text | CHECK IN ('PREFERRED','ALTERNATIVE','HIDDEN','LOCAL') | `HIDDEN` nunca enlaza (control D4) |
| skill_link_blocklist.label_norm | text | PK | Clave que nunca enlaza, con `reason` |
| skill_taxonomy_imports | — | `version` `^v\d+.\d+(.\d+)?$`, `files` jsonb (nombre, SHA-256, filas por idioma), `local_seed_sha256`, `concepts`, `labels`, `imported_at` | Una fila por importación aplicada (control D2) |

### 4.13 `candidate_invitations` (contexto `job`)

| Columna | Tipo | Restricciones | Descripción |
|---|---|---|---|
| id | uuid | PK | Identificador de la invitación |
| job_posting_id | uuid | FK → job_postings.id | Vacante para la que se invita; entidad hija del agregado `JobPosting`, no un agregado propio (BR-ELIG-09) |
| candidate_profile_id | uuid | FK → candidate_profiles.id | Candidato invitado pese a incumplir una o más `eligibility_rules` |
| invited_by_account_id | uuid | FK → accounts.id | Reclutador que invita; debe coincidir con `job_postings.recruiter_account_id` de la vacante referenciada (BR-ELIG-11), validado en la capa de aplicación |
| created_at | timestamptz | NOT NULL DEFAULT now() | Auditoría de cuándo se otorgó el bypass |

> **Construida (4-dic-2026, TDD de `job` §10.6) con dos desvíos.** (1) El candidato es `candidate_account_id` (FK → `accounts.id`), no `candidate_profile_id`. Es lo que conoce la sesión y lo que usan `ats` y el listado, y `candidate_profiles` es una tabla de `cv` (ADR-0027). (2) Revocar marca `revoked_at` en vez de borrar, para auditar quién saltó qué reglas. La unicidad es un índice parcial `WHERE revoked_at IS NULL`, así que se puede volver a invitar tras revocar.

Restricción de unicidad `(job_posting_id, candidate_profile_id)` — una invitación por candidato y vacante. Su sola existencia hace que `job-module` trate como cumplidas **todas** las `eligibility_rules` activas de esa vacante para ese candidato (BR-ELIG-10), tanto al validar el envío de `Application` como al filtrar el listado de vacantes visibles (BR-VIS-08).

### 4.14 `job_posting_scheduled_transitions` (contexto `job`)

Construida el 11-dic-2026 (`tdd/job-module.md` §10.11). Entidad hija del agregado `JobPosting`; sin datos personales.

| Columna | Tipo | Restricciones | Descripción |
|---|---|---|---|
| id | uuid | PK | Identificador de la programación |
| job_posting_id | uuid | FK → job_postings.id | Vacante dueña de la programación |
| from_status | text | NOT NULL | Estado de origen esperado al ejecutar (BR-JOB-16) |
| to_status | text | NOT NULL | Estado destino |
| (par) | | CHECK `(from_status, to_status)` en `(DRAFT,PUBLISHED)`, `(PUBLISHED,CLOSED)`, `(CLOSED,PUBLISHED)`, `(ARCHIVED,DELETED)` | El catálogo cerrado de BR-JOB-12: nunca `ARCHIVED` como destino (BR-JOB-14). Va como par porque `PUBLISHED` se alcanza desde dos orígenes |
| scheduled_at | timestamptz | NOT NULL | Fecha elegida por el reclutador, siempre en UTC |
| state | text | NOT NULL DEFAULT 'PENDING', CHECK IN ('PENDING','EXECUTED','CANCELLED','SKIPPED') | Ciclo de vida de la programación, distinto del de la vacante |
| skip_reason | text | NULL, CHECK solo si `state = 'SKIPPED'` y obligatorio entonces | `POSTING_GONE`, `EXPIRED` (BR-JOB-29), `STATE_CHANGED` (BR-JOB-16), `PUBLISHING_DENIED`, `OWNER_NOT_RECRUITER`, `REQUIRED_TO_PUBLISH` |
| created_at | timestamptz | NOT NULL | Creación |
| resolved_at | timestamptz | NULL, CHECK `(state = 'PENDING') = (resolved_at is null)` | Cuándo se ejecutó, canceló u omitió |

Índice único parcial `(job_posting_id, to_status) WHERE state = 'PENDING'`: a lo sumo una pendiente por destino y vacante (BR-JOB-15); el caso de uso cancela la anterior antes de insertar y el índice es la última defensa. Índice parcial `(scheduled_at) WHERE state = 'PENDING'` para el barrido del proceso y otro `(job_posting_id, scheduled_at desc)` para listarlas. **Anonimización:** no guarda datos personales, así que no hay nada que anonimizar; las filas viven mientras viva la vacante.

### 4.15 `application_questions` (contexto `job`)

| Columna | Tipo | Restricciones | Descripción |
|---|---|---|---|
| id | uuid | PK | Identificador de la pregunta |
| job_posting_id | uuid | FK → job_postings.id | Vacante dueña de la pregunta; entidad hija del agregado `JobPosting` (BR-APPQ-01) |
| type | varchar | NOT NULL, CHECK IN ('TEXT','YES_NO','NUMBER','SINGLE_CHOICE','MULTIPLE_CHOICE','FILE_UPLOAD') | Catálogo cerrado de tipos de pregunta (BR-APPQ-01) |
| prompt | text | NOT NULL | Texto de la pregunta tal como lo escribe el reclutador |
| required | boolean | NOT NULL DEFAULT false | Si es obligatoria para poder enviar la postulación (BR-APPQ-02) |
| options | jsonb | NULL | Lista de opciones — solo aplica a `SINGLE_CHOICE`/`MULTIPLE_CHOICE`, validado en la capa de aplicación |
| profile_field_mapping | varchar | NULL, CHECK IN ('YEARS_OF_EXPERIENCE','SKILL','LANGUAGE_PROFICIENCY','ACADEMIC_LEVEL','DESIRED_MODALITY','PREFERRED_WORK_SCHEDULE','RELOCATION_WILLINGNESS','SALARY_EXPECTATION','COUNTRY_OF_RESIDENCE','WORK_AUTHORIZATION') | Vínculo opcional a un campo cerrado del perfil (BR-APPQ-03), mismo catálogo conceptual que `eligibility_rules.rule_type`; fija el tipo de la pregunta (BR-APPQ-14) |
| mapping_parameter | varchar | NULL | Parámetro adicional cuando el mapeo lo requiere — p. ej. nombre del skill ("Java") o código de idioma ("en") |
| mapping_source | varchar | NOT NULL DEFAULT 'MANUAL', CHECK IN ('MANUAL','AI_SUGGESTED_ACCEPTED') | Audita si el vínculo lo declaró el reclutador directamente o aceptó una sugerencia por similitud semántica (BR-APPQ-04) |
| position | int | NOT NULL DEFAULT 0 | Orden de despliegue del formulario de postulación |
| created_at | timestamptz | NOT NULL DEFAULT now() | Auditoría de creación |

> **Construida el 08-dic-2026 (TDD de `job` §10.9, sub-paso 1)** con `question_type`, `profile_field` y `field_parameter` como nombres de columna, y `mapping_source` nulo si no hay vínculo (`ck_aq_link` exige que vayan juntos). `FILE_UPLOAD` entró en el `CHECK` con el sub-paso 6 (09-dic-2026).

> **Diseño del 08-dic-2026 (TDD de `job` §10.9), con las bolsas.** Se añaden `origin_kind` (`STANDARD`, `SAVED` o nulo) y `origin_id` (sin clave foránea: la bolsa se puede retirar y la copia sigue, BR-APPQ-11). Hay un `CHECK` por tipo: las preguntas de opción sin vínculo llevan de 2 a 10 opciones, y una vinculada no lleva opciones, porque las toma del catálogo del campo (BR-APPQ-14). También se añade `uq_aq_position (job_posting_id, position)`; el conjunto se reemplaza entero con la versión de la vacante.

### 4.15.1 `standard_questions` y `saved_questions` (contexto `job`)

> **`saved_questions` construida el 08-dic-2026 (sub-paso 3)** con las columnas de `application_questions` (`question_type`, `profile_field`, `field_parameter`, `mapping_source`) y sus mismos `CHECK`; `owner_account_id` referencia `accounts`. Índices: `idx_svq_company (company_id, created_at)` parcial, `idx_svq_personal (owner_account_id, created_at) WHERE company_id IS NULL` e `idx_svq_owner (owner_account_id)`. Quitar una guardada la borra.

> **`standard_questions` construida el 08-dic-2026 (TDD de `job` §10.9, sub-paso 2)**, con la semilla inicial de 13 preguntas en la misma migración, que también añade `origin_kind` y `origin_id` a `application_questions` (`ck_aq_origin`: van juntos). Las columnas se llaman como en `application_questions` (`question_type`, `profile_field`); el origen de la fila es `source` para no confundirlo con el origen de una copia. Lleva `created_at`/`updated_at` y un `CHECK` de opciones igual al de `application_questions`. `saved_questions` llega con el sub-paso 3.

| Columna | Tipo | Restricciones | Descripción |
|---|---|---|---|
| standard_questions.id | uuid | PK | |
| standard_questions.key | varchar | NOT NULL, UNIQUE | Clave estable de la semilla; las migraciones de semilla insertan con `on conflict (key) do nothing` para no pisar lo que editó un operador (BR-APPQ-10) |
| standard_questions.category / type / prompt / options / profile_field_mapping | — | mismo dominio que `application_questions` | Sin `mapping_parameter`: el reclutador lo completa al copiarla |
| standard_questions.active | boolean | NOT NULL DEFAULT true | Retirar es `false`; nunca se borra |
| standard_questions.origin | varchar | NOT NULL, CHECK IN ('SEED','OPERATOR') | |
| standard_questions.version | bigint | NOT NULL | *Compare-and-set* de los operadores |
| saved_questions.id | uuid | PK | |
| saved_questions.company_id | uuid | NULL | Empresa dueña (ADR-0024); nulo = bolsa personal de `owner_account_id` (BR-APPQ-12). Sin clave foránea: `companies` es de `auth` |
| saved_questions.owner_account_id | uuid | NOT NULL | Quien la guardó |
| saved_questions.type / prompt / required / options / profile_field_mapping / mapping_parameter | — | mismo dominio que `application_questions` | |
| saved_questions.version | bigint | NOT NULL | |

Índices: `saved_questions (company_id)` y `saved_questions (owner_account_id) WHERE company_id IS NULL`. **Anonimización:** se borran las personales de la cuenta; las de una empresa se conservan.

### 4.16 `application_answers` (contexto `ats`)

| Columna | Tipo | Restricciones | Descripción |
|---|---|---|---|
| id | uuid | PK | Identificador de la respuesta |
| application_id | uuid | FK → applications.id | Postulación a la que pertenece; vive junto a `Application`, no junto a `ApplicationQuestion` (distinto bounded context) |
| position | integer | NOT NULL, ≥ 0 | Posición de la pregunta en el formulario. Identifica la respuesta: `job` regenera los identificadores de las preguntas al reemplazar el conjunto, así que no se guarda una referencia a la pregunta (construido el 08-dic-2026, `tdd/ats-tracker-modules.md` §10.6) |
| question_type / question_prompt / question_required / question_options / profile_field / field_parameter | — | NOT NULL salvo opciones, campo y parámetro | La pregunta tal como se le hizo al candidato (BR-APPQ-13); las opciones son las propias o las del catálogo del campo vinculado |
| answer_value | jsonb | NULL | Valor de la respuesta, cuya forma depende de `question_type` (texto, booleano, número, arreglo de textos, o, para `FILE_UPLOAD`, el identificador de la fila de `answer_files` (§4.17.1): ni la clave del almacén ni una URL; el archivo se guarda aparte); nulo para una opcional sin responder y tras anonimizar (BR-DATA-05) |
| source | varchar | NOT NULL, CHECK IN ('CANDIDATE_PROVIDED','AUTO_FILLED_FROM_PROFILE') | Origen de la respuesta (BR-APPQ-05/07) |
| confirmed_by_candidate | boolean | NOT NULL DEFAULT false | El candidato vio y confirmó esta respuesta antes de enviar la postulación (BR-APPQ-06). Es `true` en toda fila guardada: una respuesta igual a la prellenada exige «Confirmo» y lo escrito se confirma al enviarlo |
| answered_at | timestamptz | NOT NULL | Momento del envío |

`source` lo decide el servidor comparando con el prellenado, nunca el cliente (`tdd/ats-tracker-modules.md` §10.6).

Restricción de unicidad `(application_id, position)` — una respuesta por pregunta y postulación. Se guarda una fila por pregunta, también las opcionales sin responder.

### 4.17 `application_follow_up_requests` y `application_follow_up_items` (contexto `ats`)

| Columna | Tipo | Restricciones | Descripción |
|---|---|---|---|
| application_follow_up_requests.id | uuid | PK | Identificador de la solicitud |
| application_follow_up_requests.application_id | uuid | FK → applications.id | Postulación sobre la que se solicita más información |
| application_follow_up_requests.requested_by_account_id | uuid | FK → accounts.id | Reclutador solicitante; debe ser el propietario de la vacante de la postulación (BR-FUP-03), validado en la capa de aplicación |
| application_follow_up_requests.status | varchar | NOT NULL DEFAULT 'PENDING', CHECK IN ('PENDING','ANSWERED') | Estado de la solicitud en conjunto (BR-FUP-04) |
| application_follow_up_requests.created_at / responded_at | timestamptz | | Auditoría |
| application_follow_up_items.id | uuid | PK | Identificador del ítem (pregunta ad-hoc) |
| application_follow_up_items.follow_up_request_id | uuid | FK → application_follow_up_requests.id | Solicitud dueña del ítem |
| application_follow_up_items.type / prompt / required / options / position | — | mismo dominio que `application_questions` | Reutiliza el catálogo de tipos de BR-APPQ-01 (BR-FUP-01/02) |
| application_follow_up_items.answer_value | jsonb | NULL | Respuesta del candidato; `NULL` mientras no responda |
| application_follow_up_items.answered_at | timestamptz | NULL | Momento de la respuesta |

**Construida el 4-dic-2026** (`tdd/ats-tracker-modules.md` §10.5): `type` admite los tipos de BR-APPQ-01 (`FILE_UPLOAD` desde el sub-paso 6 de `tdd/job-module.md` §10.9: su respuesta es el identificador de un archivo de `answer_files`); `options` y `answer_value` son arreglos JSON de textos (`ck_fui_options`, `ck_fui_answer`); `uq_fui_position` fija el orden; `ck_fur_responded` exige `responded_at` si y solo si está respondida. **Anonimización (BR-DATA-05):** `answer_value` a nulo; preguntas, estado y fechas se conservan.

`application_follow_up_items` fusiona pregunta y respuesta en una sola fila (a diferencia de `application_questions`/`application_answers`, separadas) porque cada ítem es de un solo uso, para una sola postulación — no se reutiliza contra otros candidatos.

> **`refresh_tokens` ya no vive en este esquema.** La emisión, rotación y revocación de tokens es responsabilidad exclusiva de Clavaris (repositorio separado, proyecto `Clavaris`) — JobSeeker nunca emite ni almacena sus propios tokens. Lo que antes era ADR-0009 (JWT HS256 propio de JobSeeker) quedó retirado de este repositorio; el diseño equivalente (RS256, rotación de un solo uso, `refresh_tokens` con detección de reutilización) ahora vive como ADR-0002 de Clavaris.

### 4.17.1 `answer_files` (contexto `ats`)

Los archivos con que el candidato responde una pregunta de archivo (BR-APPQ-01). Se suben **antes** de enviar el formulario o de responder un follow-up y se vinculan a una postulación al usarse.

| Columna | Tipo | Restricciones | Descripción |
|---|---|---|---|
| id | uuid | PK | Es el valor de la respuesta |
| owner_account_id | uuid | NOT NULL, FK → accounts | Quien lo subió; solo él puede usarlo |
| object_key | text | NOT NULL, UNIQUE | Clave aleatoria `answer/{uuid}` del almacén (ADR-0021); nunca sale por la API |
| display_name | text | NOT NULL | Nombre saneado; dato personal: pasa a `archivo` al anonimizar |
| file_type | text | NOT NULL, CHECK IN (PDF, DOCX, PNG, JPEG) | Detectado por contenido |
| size_bytes | bigint | NOT NULL, CHECK > 0 | |
| sha256 | text | NOT NULL, CHECK `^[0-9a-f]{64}$` | |
| uploaded_at | timestamptz | NOT NULL | |
| application_id | uuid | NULL, FK → applications | Nula mientras nadie lo use; una sola, nunca dos |
| attached_at | timestamptz | NULL | `ck_af_attached`: va con `application_id` |
| erased_at | timestamptz | NULL | BR-DATA-05: el objeto se pidió borrar; la fila se conserva |

**Vincular es una sentencia condicional** (`application_id is null and owner = :dueño and erased_at is null`): un archivo se usa una vez y solo su dueño lo usa, aunque dos envíos compitan. **Sin usar** se borra solo pasadas 24 h (`orphanAnswerFilesJob`, que además reconcilia objetos sin fila, con un tope por corrida para no vaciar el almacén ante una anomalía). Hay un tope de 20 sin usar por cuenta. **Anonimización:** `eraseOf` marca todo lo de la cuenta y pide borrar los objetos por la bandeja (`FileDeletionRequested`); las filas de `application_answers` y de follow-ups conservan el identificador.

### 4.17.2 `pipeline_substages` y `application_substages` (contexto `ats`, 10-dic-2026)

Estados internos del reclutador dentro de las cuatro columnas públicas (REQ-R-01, BR-TRACK-06). El candidato nunca los ve; por eso no entran en su exportación de datos.

| Columna | Tipo | Restricciones | Descripción |
|---|---|---|---|
| pipeline_substages.id | uuid | PK | Identificador del estado |
| pipeline_substages.job_posting_id | uuid | FK → job_postings.id | La vacante que lo define |
| pipeline_substages.stage | text | CHECK IN ('NEW','REVIEW','INTERVIEW','OFFER') | La columna pública a la que pertenece |
| pipeline_substages.name | text | CHECK 1 a 60 caracteres, único por (vacante, columna, nombre sin mayúsculas) | Nombre que ve el reclutador |
| pipeline_substages.position | integer | CHECK ≥ 0 | Orden dentro de la columna |
| pipeline_substages.created_at | timestamptz | NOT NULL | |
| application_substages.application_id | uuid | PK, FK → applications.id | Una postulación tiene a lo sumo un estado interno |
| application_substages.substage_id | uuid | FK → pipeline_substages.id, ON DELETE CASCADE | Borrar el estado deja la postulación sin etiqueta, en su columna |
| application_substages.assigned_at | timestamptz | NOT NULL | |

### 4.17.3 `application_notes` (contexto `ats`, 10-dic-2026)

Notas internas del reclutador sobre una postulación (REQ-R-02, BR-TRACK-07). El candidato no las ve y no entran en su exportación.

| Columna | Tipo | Restricciones | Descripción |
|---|---|---|---|
| application_notes.id | uuid | PK | Identificador de la nota |
| application_notes.application_id | uuid | FK → applications.id | La postulación |
| application_notes.author_account_id | uuid | FK → accounts.id | Quien la escribió; solo él la edita o quita |
| application_notes.body | text | CHECK: 1 a 2 000 caracteres, o vacío si fue vaciada | El texto |
| application_notes.created_at / updated_at | timestamptz | NOT NULL | |
| application_notes.erased_at | timestamptz | NULL | Momento en que la anonimización del candidato vació el texto (BR-DATA-05) |

### 4.17.4 `abuse_reports` (contexto `auth`, 10-dic-2026)

Denuncias de abuso (REQ-P-05, BR-MOD-01 a 04). El objetivo es un identificador opaco **sin clave foránea**: la tabla es de `auth` y el objetivo vive en `job` o `cv`.

| Columna | Tipo | Restricciones | Descripción |
|---|---|---|---|
| abuse_reports.id | uuid | PK | Identificador de la denuncia |
| abuse_reports.reporter_account_id | uuid | FK → accounts.id | Quien denunció; nunca se muestra al denunciado |
| abuse_reports.target_kind / target_id | text / uuid | CHECK IN ('JOB_POSTING','PROFILE') | Lo denunciado |
| abuse_reports.reason | text | CHECK IN ('FRAUD','OFFENSIVE','FALSE_DATA','OTHER') | Motivo del catálogo |
| abuse_reports.note | text | NULL, hasta 500 caracteres | Texto libre de quien denunció |
| abuse_reports.status | text | CHECK IN ('OPEN','DISMISSED','ACTIONED') | Una abierta por (denunciante, objetivo): índice único parcial |
| abuse_reports.resolved_by_account_id / resolution_note / resolved_at | uuid / text / timestamptz | Presentes solo si no está abierta | La decisión del operador |

### 4.17.5 `stage_messages` (contexto `ats`) y `saved_job_searches` (contexto `job`), 10-dic-2026

| Columna | Tipo | Restricciones | Descripción |
|---|---|---|---|
| stage_messages.job_posting_id / stage | uuid / text | PK compuesta, FK → job_postings.id | Un mensaje por vacante y columna (REQ-R-06, BR-TRACK-09) |
| stage_messages.body | text | CHECK 1 a 500 caracteres | Texto plano para el candidato; nunca viaja por correo |
| saved_job_searches.id / account_id | uuid | PK / FK → accounts.id | Una búsqueda guardada (REQ-C-02, BR-JOB-28); hasta 10 por cuenta |
| saved_job_searches.query_text / modality / country | text | CHECK: al menos uno presente | Los criterios; país ISO de dos letras |
| saved_job_searches.frequency | text | CHECK IN ('DAILY','WEEKLY') | Cada cuánto se avisa |
| saved_job_searches.last_checked_at | timestamptz | NOT NULL | Hasta dónde ya se miró: solo cuenta lo publicado después |

### 4.17.6 `candidate_profile_moderation` (contexto `cv`, 11-dic-2026)

Perfiles que un operador retiró de los sugeridos tras una denuncia (REQ-P-05, BR-MOD-03, TD-087). Es una decisión de la plataforma y por eso no vive en `candidate_profiles.discoverable`, que es elección de la persona. Un operador puede quitar una fila (BR-MOD-05). No entra en su exportación de datos (BR-MOD-04).

| Columna | Tipo | Restricciones | Descripción |
|---|---|---|---|
| candidate_profile_moderation.candidate_profile_id | uuid | PK, FK → candidate_profiles.id | El perfil retirado; solo se agrega |
| candidate_profile_moderation.hidden_at | timestamptz | NOT NULL | Cuándo se retiró |

### 4.18 `outbox_events`, `processed_events`, `idempotency_keys` y `audit_log` (módulo `app`)

Infraestructura transversal, sin claves foráneas (ADR-0027): el historial de auditoría y la deduplicación deben sobrevivir a la anonimización de una cuenta. Ninguna guarda PII (BR-DATA-01). Migraciones en `app/src/main/resources/db/migration`.

| Tabla | Para qué | Columnas y restricciones clave |
|---|---|---|
| `outbox_events` | Bandeja de salida transaccional (ADR-0016) | `id` (PK), `aggregate_type`, `aggregate_id`, `aggregate_version`, `event_type`, `event_version`, `payload` (jsonb), `trace_id`, `status` ∈ {`PENDING`, `PROCESSED`, `FAILED`}, `attempts`, `created_at`, `available_at`, `processed_at`. `processed_at` está presente si y solo si `status = 'PROCESSED'`. Índice parcial de pendientes por `available_at` |
| `processed_events` | Deduplicación de consumidores idempotentes y de los webhooks de Clavaris (ADR-0016 decisiones 3 y 11) | PK `(consumer, event_id)`, `processed_at`; se conserva al menos 30 días |
| `idempotency_keys` | Idempotencia de los `POST` que crean recursos (`Idempotency-Key`; el primero es postular). Se conserva 24 h (`jobseeker.idempotency.retention`, nunca menos de una hora) y se purga cada hora por tandas (TD-R56) | PK `(account_id, key)`, `request_hash` (SHA-256 hexadecimal, `char(64)`), `response` (jsonb: una cadena con lo que el caso de uso guardó, la postulación creada), `created_at` |
| `audit_log` | Auditoría de acciones relevantes (REQ-P-04): decisiones de operadores, capacidad de reclutador, cambios de estado de vacantes y postulaciones, invitaciones, acceso del reclutador a datos y CV de postulantes, y solicitud, cancelación, anonimización y borrado de identidad de una cuenta (lo que muestran los sugeridos queda aparte, en `profile_view_log`). Se conserva 24 meses (`jobseeker.audit.retention`, nunca menos de un año) y se purga a diario por tandas con el índice `(at)` (TD-010) | `id` (PK), `at`, `actor_account_id`, `organization_id`, `action`, `target_type`, `target_id`, `trace_id`, `details` (jsonb, sin PII) |

### 4.19 `account_activity`, `survey_responses` y `survey_dismissals` (contexto `auth`)

Medición de producto (REQ-P-07, `tdd/product-measurement.md`). Sin claves foráneas y sin datos personales.

| Tabla | Para qué | Columnas |
|---|---|---|
| `account_activity` | Una fila por cuenta, día (UTC) y categoría de acción | `account_id`, `day`, `category` (PK las tres) |
| `survey_responses` | SUS y NPS contestados juntos | `account_id` (nulo tras anonimizar), `as_candidate`, `as_recruiter`, `sus_answers`, `sus_score`, `nps_score`, `answered_at` |
| `survey_dismissals` | Invitaciones descartadas | `account_id` (PK), `dismissed_at` |

## 5. Índices y consideraciones de rendimiento

| Índice | Justificación |
|---|---|
| `idx_pe_embedding_hnsw` — HNSW (`vector_cosine_ops`) sobre `profile_embeddings.embedding`, **parcial** `WHERE discoverable AND embedding IS NOT NULL` | Búsqueda de similitud semántica eficiente (NFR-PERF-01) solo sobre candidatos descubribles (BR-VIS-04); excluye perfiles anonimizados (BR-DATA-05) |
| `idx_je_embedding_hnsw` — HNSW sobre `job_embeddings.embedding`, **parcial** `WHERE published AND embedding IS NOT NULL` | Ídem, lado vacante; una vacante no publicada nunca es candidata a scoring (BR-JOB-06/11) |
| `idx_pe_embedding_model` sobre `profile_embeddings (embedding_model)` parcial `WHERE embedding IS NOT NULL` (y el equivalente de vacantes) | Contar y localizar vectores que no son del modelo vigente durante un cambio de modelo (§5.1) |
| `compatibility_scores (cv_profile_id, job_posting_id, computed_at DESC)` | Recuperar el score vigente sin escanear histórico completo |
| `applications (job_posting_id, status)` | Renderizado del pipeline de reclutador con hasta 200 candidatos (NFR-PERF-02) |
| `application_profile_snapshots (job_posting_id)` | El recálculo de una vacante encuentra a sus postulantes aunque aún no tengan puntaje (TD-R57) |
| `candidate_profiles (discoverable)` parcial (`WHERE discoverable = true`) | Acelera la consulta de sugerencia de candidatos (BR-MATCH-06), que filtra primero por descubribilidad antes de rankear por similitud/score |
| `candidate_profiles (availability_status)` | Soporta el `ORDER BY` que prioriza `OPEN_TO_WORK` en el listado de sugeridos (BR-MATCH-07) sin escanear toda la tabla |
| `job_postings (recruiting_stage)` | La consulta de generación de sugerencias (BR-MATCH-06) excluye vacantes en `REVIEWING` (BR-MATCH-08) antes de calcular/rankear |
| `candidate_availability_exclusions (candidate_profile_id, excluded_account_id)` (único) | Lookup directo de "¿esta cuenta está excluida por este candidato?" en cada consulta de sugerencia (BR-MATCH-09) y de visibilidad de estado (BR-VIS-06) |
| `eligibility_rules (job_posting_id, active)` | La validación de postulación (BR-ELIG-02/03) y el filtrado de listado de vacantes (BR-ELIG-04) leen solo las reglas activas de una vacante en cada solicitud |
| `candidate_work_authorizations (candidate_profile_id, country)` (único, ya declarado como restricción) | Lookup directo al evaluar reglas de tipo `WORK_AUTHORIZATION` |
| `candidate_languages (candidate_profile_id, language)` (único, ya declarado como restricción) | Lookup directo al evaluar reglas de tipo `LANGUAGE_PROFICIENCY` |
| `candidate_invitations (job_posting_id, candidate_profile_id)` (único, ya declarado como restricción) | Lookup directo de "¿este candidato tiene bypass para esta vacante?" en cada validación de postulación (BR-ELIG-10) y en cada consulta de listado de vacantes visibles (BR-VIS-08) |
| `job_postings (status, closed_at)` parcial (`WHERE status = 'CLOSED'`) | El batch de archivado automático (BR-JOB-06) recorre solo vacantes cerradas vencidas (`closed_at + archivalDelayDays < now()`) sin escanear toda la tabla |
| `job_postings (status)` | Filtra el listado/búsqueda general de candidatos a solo `PUBLISHED`/`CLOSED` (BR-JOB-11) en cada consulta |
| `job_posting_scheduled_transitions (state, scheduled_at)` parcial (`WHERE state = 'PENDING'`) | El batch de ejecución de transiciones programadas (BR-JOB-16) recorre solo las pendientes vencidas (`scheduled_at <= now()`) sin escanear toda la tabla |
| `application_questions (job_posting_id, position)` | Recupera el formulario de postulación completo en el orden de despliegue configurado por el reclutador |
| `application_answers (application_id, position)` (único `uq_aa_position`) | Recupera todas las respuestas de una postulación para mostrarlas en el pipeline (BR-APPQ-09) |
| `application_follow_up_requests (application_id, status)` | Filtra solicitudes `PENDING` de una postulación, tanto en el tracker del candidato como en el pipeline del reclutador |
| `experiences (professional_profile_id)`, `education_entries (professional_profile_id)`, `certifications (professional_profile_id)`, `projects (professional_profile_id)` | Cargar el `ProfessionalProfile` completo (perfil de candidato o de reclutador, ADR-0008) en una sola consulta por tabla |
| `accounts (deletion_status, scheduled_anonymization_at)` parcial (`WHERE deletion_status = 'PENDING_DELETION'`) | El batch `AnonymizeExpiredAccountDeletionsUseCase` (ADR-0013) recorre solo cuentas pendientes vencidas, mismo patrón que el índice de archivado de `job_postings` |

### 5.1 Embeddings versionados y cambio de modelo (ADR-0018)

DDL exacto y procedimiento ejecutable en `architecture-review-2026-11/anexos/embeddings-esquema/`. **Medido el 18-nov-2026** en PostgreSQL 16.16 + pgvector 0.8.7 (imagen `pgvector/pgvector:pg16`), con 10.000 candidatos de 1024 dimensiones y 2.000 vacantes. El experimento de recall se repitió el 20-nov-2026 en PostgreSQL 17.12 (la versión de producción, ADR-0028) con el mismo resultado. El Postgres gestionado de Supabase **no** se ha probado (versión de pgvector y `hnsw.iterative_scan` pendientes de comprobar, `07-spike-bibliotecas-java-25.md`).

| Consulta | Plan | Mediana | p95 |
|---|---|---|---|
| Top-20 de candidatos descubribles por similitud coseno | **HNSW** (`idx_pe_embedding_hnsw`) | 4,6 ms | 10 ms |
| Lo mismo con un filtro selectivo adicional (país, ~14 %) | Escaneo exacto + ordenación (el planificador descarta el índice) | 16 ms | 20 ms |
| Vacantes publicadas (2.000 filas) | Escaneo exacto + ordenación | 10 ms | 23 ms |

Tamaños: tabla ≈ 110 MB en total (los vectores van a TOAST) y índice HNSW de 1024 dim ≈ 54 MB; con 768 dim, 27 MB. Para que el índice se use, el vector de consulta debe llegar como **parámetro o literal**, no como columna de otra tabla unida; se fija `hnsw.iterative_scan = relaxed_order` en la sesión que consulta. Con filtros selectivos el escaneo exacto es correcto y rápido a esta escala; se revisa si los perfiles descubribles superan ~10⁵.

**Calidad de la búsqueda (medida el 18-nov-2026 con vectores reales de `qwen3-embedding:0.6b`, `anexos/embeddings-esquema/recall/`):** con el predicado del índice, recall@20 ≈ 0,998 con `ef_search` por defecto. **Con un filtro adicional selectivo y sin `hnsw.iterative_scan` el recall cae a 0,38**; con `relaxed_order` vuelve a ≈ 1,0. Regla: toda consulta de similitud con filtros extra fija `SET LOCAL hnsw.iterative_scan = relaxed_order` (exige pgvector ≥ 0,8.0). **Aplicada en `nearestDiscoverable` (TD-R28)** junto con `ef_search` no menor que la página; medida con la consulta real en `11-medicion-recuperacion-vectorial-y-latencia-de-embeddings.md`. Los corpus de 10.000 son semisintéticos (combinaciones de 80 vectores reales): cota optimista; los vectores aleatorios uniformes dan un recall de 0,28 y no sirven para medir calidad.

**Regla:** el modelo es un parámetro, no una constante (ADR-0018). Hay **un slot vigente** (`embedding*`) y, solo durante un cambio de modelo, **un slot siguiente** (`embedding_next*`) con las mismas seis columnas, su propia restricción `ck_*_embedding_next_complete` y su propio índice parcial. Nunca se hace `ALTER COLUMN TYPE` sobre un vector en uso.

**Procedimiento de cambio de modelo** (probado de extremo a extremo, 1024 → 768 dim, 10.000 filas):

| Paso | Qué hace | Medido |
|---|---|---|
| 1. Expandir (Flyway) | `ADD COLUMN embedding_next vector(N2)` y las otras cinco, más su `CHECK`. Solo metadatos, sin reescribir la tabla | 0,44 s |
| 2. Doble escritura | El consumidor `embedentity` calcula con **ambos** modelos y escribe los dos slots; un *job* por lotes rellena las filas con `embedding_next IS NULL` (el hash de contenido evita recalcular lo ya hecho) | 31 s para 10.000 filas (sin contar el tiempo de Ollama) |
| 3. Índice | `CREATE INDEX CONCURRENTLY` sobre `embedding_next` (no bloquea escrituras) | 22 s |
| 4. Sombra y calibración | Se puntúa con el slot siguiente en paralelo, se ajusta la calibración (Platt) del modelo nuevo con pares etiquetados y se compara la precisión; la consulta usa el índice nuevo | — |
| 5. Cambio | Una transacción con `lock_timeout`: borrar el índice y las columnas vigentes, renombrar `embedding_next*` → `embedding*` y el índice y la restricción. Solo metadatos; el índice renombrado sigue usándose | 1,3 s |
| 6. Nueva `algorithm_version` | Pasa a incluir el modelo nuevo; los scores calculados con el anterior se conservan como histórico (BR-MATCH-04) | — |

**Advertencias** (medidas con Hibernate en la revisión de noviembre; la implementación es JDBC explícito, ADR-0032, así que lo que dependía del mapeo de entidades ya no aplica, pero sí lo que depende de la base):
- **El cambio (paso 5) y la versión de la aplicación deben salir juntos** (medido el 18-nov-2026, `09-verificacion-supabase-hibernate-despliegue.md` §5): la versión anterior de la aplicación escribe en las columnas que el cambio elimina o renombra. Con una instancia v1 trabajando, el cambio produjo **24 operaciones correctas y 104 fallidas** (`column embedding_next does not exist`) hasta reemplazarla, y una v1 que arranca después no arranca (`missing column`). Con **una instancia** (topología de ADR-0026, Flyway al arrancar la versión nueva) la ventana es el reinicio, de segundos. **Con varias instancias el procedimiento actual no es seguro**; en ese caso hay que pasar a un diseño sin renombrado (dos slots permanentes con indicador de slot activo en configuración), que **no se ha probado**.
- **Nada comprueba solo la longitud del vector:** una aplicación configurada para 768 dimensiones arrancó sin queja contra una columna de 1024 y falló en la primera escritura. La aplicación **debe comprobar al arrancar** `format_type(atttypid, atttypmod)` de `embedding` contra la dimensión configurada y fallar con un mensaje claro (probado).
- **Mapeo JPA** (histórico: probado con Hibernate 7.4.13 antes de adoptar JDBC, ADR-0032): `@JdbcTypeCode(SqlTypes.VECTOR) @Array(length = N)` para el vector; el hash `char(64)` exige `@JdbcTypeCode(SqlTypes.CHAR) @Column(length = 64)` (con `columnDefinition` la validación de esquema rompe el arranque); en Boot 4 `@EntityScan` está en `org.springframework.boot.persistence.autoconfigure`. La similitud se escribe en HQL como `cosine_distance(c.embedding, :q)`, que Hibernate traduce al operador `<=>`; `hnsw.iterative_scan` se fija con `SET LOCAL` dentro de la transacción.
- **Planificador:** no fijar `plan_cache_mode=force_generic_plan` (con `LIMIT` parametrizado abandona el índice). A 768 dimensiones y 10.000 filas el planificador eligió escaneo exacto (mediana 40 ms) en vez de HNSW forzado (6,7 ms); ambos caben en NFR-PERF-01 en una consulta aislada, pero bajo concurrencia el escaneo exacto no (765 ms de media a 100 personas). Desde TD-R68 las consultas de vecinos toman siempre el índice con `enable_sort = off` local a la transacción (`docs/05-engineering/load-testing.md` §4).
- **Pooler de Supabase:** la aplicación usa el modo transacción (6543) con `prepareThreshold=0`, solo transacciones y `SET LOCAL`; Flyway usa la conexión directa o el modo sesión (5432) por su bloqueo de sesión (`09-…` §3).
- Cambiar a un modelo de otra **dimensión** es lo que obliga a este procedimiento; entre modelos de la misma dimensión basta recalcular, pero la calibración se rehace siempre (el coseno bruto no es comparable entre modelos, ADR-0018).
- El índice nuevo cuesta tiempo y memoria de construcción proporcionales al número de filas; con ~10⁴ filas es de segundos, no un problema a esta escala.

## 6. Preguntas abiertas

- **[Resuelta 27-nov-2026: la persistencia es JDBC explícito (ADR-0032); cada sentencia nombra la columna del slot, así que no hay un mapeo estático que decidir]** ¿Cómo se mapean en Hibernate los dos slots de embedding durante un cambio de modelo (`@Array(length = …)` es estático por entidad)? Hay que decidir si el mapeo del slot siguiente vive en una entidad aparte o en la misma durante la fase de expansión, y probarlo en el *walking skeleton* (`@Array(length = 768)` con `ddl-auto=validate` ya se verificó para un único slot, `07-spike-bibliotecas-java-25.md`).
- Recall con un corpus **real** de miles de perfiles distintos: se midió con vectores reales pero sobre corpus semisintéticos (cota optimista, §5.1). Falta repetirlo con los datos de la cohorte o con el corpus del protocolo de 300 pares, con filtros más selectivos que el país.
- **[Resuelta 23-nov-2026: texto libre en la Ola 1 con `skill_id` ya previsto, §4.12; la taxonomía la decide el ADR-0019]** ¿Se requiere una tabla de catálogo de habilidades (`skills_catalog`) normalizada, o `candidate_skills.skill_name` permanece como texto libre en el MVP? (ver pregunta equivalente en `domain-model.md`)
- ¿El histórico completo de `compatibility_scores` se conserva indefinidamente o se define una política de retención/purga?
- **[Resuelta 27-nov-2026, decisiones D1 y D3 del TDD de `ats`]** ¿`applications.status` usa un conjunto fijo de valores (enum a nivel de aplicación) o una tabla de catálogo `application_statuses` para permitir configurarlos por reclutador? Fijos: el estado y las columnas públicas del tablero son comunes a todos. Lo configurable por reclutador son sus estados internos dentro de cada columna, que llegan en la Ola 2 como tabla propia con un `internal_stage_id` opcional en la postulación, y nunca los ve el candidato (BR-TRACK-03). Un descarte puede reabrirlo el reclutador (BR-TRACK-04).
- ¿La consulta de candidatos sugeridos (BR-MATCH-06) pagina/limita resultados por un top-N configurable, y ese N es el mismo para toda vacante o configurable por reclutador?
- **[Resuelta 23-nov-2026: se valida en la aplicación contra ISO 3166-1 alfa-2, sin tabla de catálogo; `tdd/cv-module.md` §3.1]** ¿`country` (en `job_postings` y `candidate_profiles.country_of_residence`) se valida contra un catálogo normalizado (tabla `countries` con código ISO-3166) o permanece como texto libre validado solo en la capa de presentación en el MVP?
- **[Resuelta 4-dic-2026: se valida en la aplicación con un validador por tipo, `EligibilityRules.of`; TDD de `job` §10.6]** ¿`eligibility_rules.criteria` (jsonb) se valida con un JSON Schema por `rule_type` a nivel de aplicación antes de persistir, para evitar filas con estructura inconsistente que rompan la evaluación en tiempo de postulación?
- **[Resuelta 4-dic-2026: se calcula en cada consulta dentro del SQL del listado, sin caché ni evento; TDD de `job` §10.6]** ¿El listado de vacantes filtrado por elegibilidad (BR-ELIG-04) se cachea en Redis por candidato (mismo mecanismo que `score:{cv_hash}:{job_hash}`), invalidado por `JobEligibilityRuleChangedEvent`/`ProfileUpdatedEvent`, o se calcula en cada consulta dado que es una comparación barata (sin llamada a Ollama)?
- **[Resuelta 4-dic-2026: `revoked_at` nulable; TDD de `job` §10.6]** ¿`candidate_invitations` necesita una columna de estado (p. ej. `status` revocada/activa) para soportar revocación (BR-ELIG-13), o el MVP la trata como un registro inmutable que solo se elimina (DELETE) si se revoca?
- ¿`archivalDelayDays` (BR-JOB-06) se lee de `application.yml`/variables de entorno (constante de sistema, sin tabla propia) o se modela como tabla de configuración editable en runtime? Determina si `job_postings` es la única tabla nueva de este cambio o si se requiere una tabla `system_configuration` de propósito general.
- ¿El batch de archivado (`ArchiveExpiredClosedJobPostingsUseCase`) corre como `@Scheduled` dentro del propio proceso Spring Boot, o requiere un mecanismo de cron/job runner externo? Afecta si se necesita una tabla de auditoría de ejecuciones del batch (`job_archival_runs`) para observabilidad (NFR-OBS-01).
- ¿El batch de transiciones programadas (`ExecuteScheduledJobPostingTransitionsUseCase`) se unifica con el batch de archivado en un mismo proceso periódico, dado que ambos recorren `job_postings`/entidades hijas por tiempo vencido, o se mantienen como dos casos de uso independientes en `application/usecase/` de `job-module`?
- **[Resuelta 09-dic-2026: el almacén de ADR-0021, con el propósito `ANSWER`; `answer_value` guarda el identificador de la fila de `answer_files` y esa fila la clave del objeto, TDD de `job` §10.9]** ¿Dónde se almacenan físicamente los archivos de `answer_value` para preguntas `FILE_UPLOAD`?
- **[Resuelta 08-dic-2026: con un `CHECK` por tipo, como `application_follow_up_items`, §4.15]** ¿`application_questions.options` (jsonb) se valida con una constraint `CHECK` o solo en la capa de aplicación?
- **[Resuelta 23-nov-2026: la fila se conserva y deja de ser descubrible; `tdd/cv-module.md` §5]** ¿Qué ocurre con `candidate_profiles`/`recruiter_profiles` si la cuenta deshabilita esa capacidad — se conservan (`is_candidate_enabled`/`is_recruiter_enabled` en `false` pero la fila permanece, permitiendo reactivar sin perder datos) o requieren su propio soft-delete, análogo a `job_postings.deleted_at` (BR-JOB-09)? `professional_profiles` en cualquier caso permanece mientras exista al menos una capacidad habilitada (CHECK de `accounts`).
- **[Resuelta 23-nov-2026: el disparo es el evento, condicionado a la capacidad de candidato; §4.2]** ¿`professional_profiles.updated_at` dispara `ProfileUpdatedEvent` incluso cuando la cuenta **no** tiene `is_candidate_enabled` (p. ej. solo tiene capacidad de reclutador)? La emisión debería quedar condicionada a esa capacidad para no generar recálculos de score inexistentes (ver fila del evento en `domain-model.md` §6).
- ¿`applications.candidate_profile_id` necesita distinguir, en algún reporte o vista, si el candidato postulante también tiene capacidad de reclutador (BR-ACCT-01), o es una distinción puramente interna sin relevancia para el pipeline del reclutador receptor?
- ¿Cada request de JobSeeker consulta `userinfo` de Clavaris en vivo (más simple, más latencia) o se cachea el perfil básico (nombre, email) por la duración del access token (15 min, menos llamadas, riesgo de mostrar un dato ligeramente desactualizado si cambia a mitad de sesión)?
- `accountDeletionGracePeriodDays` (ADR-0013) — ¿dónde vive esta constante? Mismo patrón de pregunta ya abierto para `archivalDelayDays` (¿`application.yml` o tabla de configuración editable?).
