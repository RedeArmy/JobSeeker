# TDD — `job-module`
## Sistema Inteligente de Análisis de Compatibilidad CV-Vacante con CRM de Postulaciones

| Campo | Valor |
|---|---|
| **Estado** | 🟡 En revisión |
| **Versión** | 1.6 (diseño de las preguntas de postulación y sus bolsas, §10.9); 1.5 (Ola 1 construida: sub-pasos 1 a 6, §10.1, las pantallas de vacantes, §10.3 y §10.4, y la búsqueda, §10.5; Ola 2: reglas de elegibilidad, §10.6, e invitación directa, §10.7; enlace de requisitos a la taxonomía, §10.8) |
| **Fecha** | 23-nov-2026 |
| **Documentos relacionados** | ADR-0007 (modelo genérico `ruleType`/`criteria`), ADR-0016 (bandeja de salida), ADR-0027 (migraciones), `domain-model.md` §4.1, `data-model.md` §4.6, §4.11 y §4.13 a §4.15, `tdd/cv-module.md` §7 y §3.1, BR-JOB-01 a 21, BR-ELIG-01 a 13, BR-APPQ-01 a 14, BR-FUP-01 a 05, BR-VIS-07 y 08, BR-MATCH-08 |

---

## 1. Qué cubre este documento

El *Technical Design Document* del módulo `job`: la vacante, su ciclo de vida, la elegibilidad, la invitación directa y las preguntas de postulación. Las reglas ya están en `business-rules.md` §3 a §3.4 y el modelo en `domain-model.md` y `data-model.md`; aquí se fija **cómo se construye**, módulo por módulo y por ola, porque `job` crece en las tres:

| Ola | Qué entrega `job` | Bloque de la hoja de ruta |
|---|---|---|
| **1** | La vacante y su ciclo de vida **manual** (`DRAFT → PUBLISHED ⇄ CLOSED → ARCHIVED → DELETED`), requisitos estructurados, pausa de postulaciones y etapa de reclutamiento | «Vacante — ciclo de vida manual» (2 sprints) |
| **2** | Reglas de elegibilidad, invitación directa, preguntas de postulación con vínculo al perfil y solicitudes de información adicional | Ola 2 (screening) |
| **3** | Automatización: transiciones programadas y encadenadas. El **archivado automático** se adelantó a la Ola 1 el 10-dic-2026 (§10.10) | Ola 3 (lifecycle) |

Este documento **nombra las carpetas de casos de uso** de `job` (hoy solo existen las tres que el repositorio ya comprometió: `validatejobeligibility`, `archiveexpiredclosedjobpostings` y `executescheduledjobpostingtransitions`). El detalle de sub-pasos de la Ola 1 es lo que se puede implementar ya; lo de las olas 2 y 3 queda diseñado aquí **y se reconfirma al empezar cada ola**, porque las decisiones de dependencias (taxonomía, perfil) pueden haberse movido.

## 2. Reparto de responsabilidades

| Pieza | Dónde | Por qué allí |
|---|---|---|
| Máquina de estados y sus invariantes | `job`, `domain.model` | Lógica de negocio sin Spring (ARCH-01); una transición inválida no debe poder construirse |
| Evaluación de reglas de elegibilidad | `job`, `domain.service` | Función pura `(reglas, datos del candidato) → incumplimientos`; ver §6 |
| Casos de uso y puertos | `job`, `application.usecase.<caso>` | Un caso de uso por carpeta; el límite transaccional es el caso de uso |
| Lectura del perfil del candidato | `infrastructure.adapter.out.cv` | Usa la lectura pública de `cv` (`tdd/cv-module.md` §7) y la traduce a la proyección propia de `job`; `job` nunca lee las tablas de `cv` |
| Persistencia | `infrastructure.adapter.out.persistence` | JDBC, como en `auth` y `cv` |
| Controladores | `infrastructure.adapter.in.web` | JSON y HTMX; ARCH-08 |
| Lotes de archivado y de transiciones | `infrastructure.adapter.in.scheduled` | `@Scheduled` solo en infraestructura (ARCH-09); el caso de uso no sabe que lo dispara un reloj |

## 3. Modelo de dominio

Un solo agregado grande, `JobPosting`, con entidades hijas que **no** son agregados propios (`domain-model.md` §4):

| Parte | Contenido | Invariantes principales |
|---|---|---|
| `JobPosting` (raíz) | dueño (`recruiterAccountId`), título, descripción, modalidad, país, rango salarial, estado, `acceptingApplications`, `recruitingStage`, fechas de cierre y archivado | Solo el dueño actúa (BR-JOB-01, BR-VIS-03); el estado solo cambia por una transición válida; un rango salarial lleva moneda y periodo (BR-JOB-21) |
| `JobRequirement` | habilidad (enlazada o en texto), nivel mínimo, obligatoria o deseable | Publicar exige título, descripción y **al menos un requisito estructurado** (BR-JOB-02) |
| `EligibilityRule` (Ola 2) | `ruleType` del catálogo cerrado, `criteria`, `hideIfNotEligible`, `active` | El catálogo de tipos es cerrado y excluye edad, género y categorías protegidas (BR-ELIG-01) |
| `CandidateInvitation` (Ola 2) | candidato, reclutador que invita | Una por candidato y vacante; solo el dueño la crea (BR-ELIG-11) |
| `ApplicationQuestion` (Ola 2) | tipo, opciones, obligatoria, vínculo a un campo del perfil | El vínculo manual o sugerido lo confirma siempre el reclutador (BR-APPQ-03/04) |
| `ScheduledTransition` (Ola 3) | origen, destino, fecha, estado | A lo sumo una pendiente por destino (BR-JOB-15); `ARCHIVED` nunca es programable (BR-JOB-14) |

### 3.1 La máquina de estados

La tabla de transiciones es **la única fuente** de qué puede pasar y se prueba exhaustivamente (cada par `(origen, destino)` posible, válido o no):

| Desde | Hacia | Quién | Regla |
|---|---|---|---|
| `DRAFT` | `PUBLISHED` | dueño | BR-JOB-02, BR-JOB-12 |
| `DRAFT` | `DELETED` | dueño | descartar borrador |
| `PUBLISHED` | `CLOSED` | dueño | BR-JOB-03; inicia el conteo de archivado |
| `CLOSED` | `PUBLISHED` | dueño | BR-JOB-07; cancela el conteo |
| `CLOSED` | `ARCHIVED` | sistema | BR-JOB-06, BR-JOB-14: automática y no programable |
| `ARCHIVED` | `DELETED` | dueño | BR-JOB-08, BR-JOB-09: borrado lógico (*tombstone*), nunca físico |
| `DELETED` | — | nadie | terminal |

`acceptingApplications` (BR-JOB-10) y `recruitingStage` (BR-JOB-04: `HIRING` o `REVIEWING`) son **ejes independientes** del estado y solo tienen efecto con la vacante `PUBLISHED`; no inician el conteo de archivado.

**Visibilidad (BR-JOB-11).** El listado general de candidatos solo incluye `PUBLISHED` y `CLOSED` (esta última marcada). `DRAFT`, `ARCHIVED` y `DELETED` no aparecen para nadie, y el filtro por elegibilidad (BR-ELIG-04) o la excepción de invitación (BR-VIS-08) se aplican **después** de esa regla, nunca antes.

## 4. Casos de uso

Carpetas de `job-module/src/main/java/com/usac/jobseeker/job/application/usecase/`.

### 4.1 Ola 1: vacante con ciclo de vida manual

| Carpeta | Qué hace | Capacidad | Evento |
|---|---|---|---|
| `createjobposting` | Crea la vacante en `DRAFT` con título, descripción, modalidad, país y rango salarial opcional | reclutador | — |
| `updatejobposting` | Edita una vacante propia (en `DRAFT`, `PUBLISHED` o `CLOSED`) con control de versión | reclutador, dueño | `JobPostingUpdated` si ya estaba publicada (BR-MATCH-03) |
| `managejobrequirements` | Añade, modifica y quita requisitos estructurados | reclutador, dueño | `JobPostingUpdated` |
| `transitionjobposting` | Ejecuta una transición manual válida de §3.1; compara y cambia el estado de forma atómica | reclutador, dueño | `JobPostingPublished`, `…Closed`, `…Reopened`, `…Archived`, `…Deleted` |
| `setacceptingapplications` | Pausa o reanuda la recepción de postulaciones | reclutador, dueño | — |
| `setrecruitingstage` | Cambia `HIRING` / `REVIEWING` | reclutador, dueño | `JobPostingRecruitingStageChanged` (BR-MATCH-08) |
| `getjobposting` | Una vacante, para su dueño o para un candidato **según su visibilidad** | cualquiera | — |
| `listjobpostings` | **Construido (28-nov-2026, TD-050).** Listado propio del reclutador (`MINE`) y listado general del candidato (`OPEN`), filtrados en SQL (§5, §10.3) | reclutador / candidato | — |
| `getownedjobstate` | Estado y etapa de una vacante **propia**, como texto, sin leerla entera: vacío si no existe, está eliminada o es de otro (BR-VIS-03); lo usa `matching` para comprobar la propiedad | interna | — |
| `getapplicationgate` | **Construido (sub-paso 2 de `ats`, 27-nov-2026).** Para una cuenta y una vacante: `OPEN`, `NOT_FOUND`, `NOT_ACCEPTING` (BR-JOB-10) u `OWN_JOB` (BR-ACCT-05) (`tdd/ats-tracker-modules.md` §5) | interna | — |
| `getpostingsummaries` | **Construido (sub-paso 3 de `ats`, 28-nov-2026).** Por lotes, el título y el estado de unas vacantes **incluidas las eliminadas** (BR-JOB-09), para el tracker del candidato (`tdd/ats-tracker-modules.md` §5) | interna | — |
| `getjobsignals` | Lectura para `matching`: requisitos, país, modalidad y salario con moneda y periodo, **sin** datos del reclutador | interna | — |
| `reassignownerpostings` | **Construido (29-nov-2026, BR-JOB-23 a 25).** Traspasa al respaldo, devuelve o cierra las vacantes de quien pide eliminar su cuenta, la cancela, se anonimiza o deja su empresa; lo disparan los eventos de `auth` (`tdd/company-backup.md` §4) | interna | `JobPostingClosed` |

### 4.2 Ola 2: screening

| Carpeta | Qué hace | Evento |
|---|---|---|
| `manageeligibilityrules` | **Construido (4-dic-2026, §10.6).** Crea, modifica, activa y desactiva reglas de una vacante propia; no es retroactivo (BR-ELIG-07) | ninguno (§10.6) |
| `geteligibilityrules` | **Construido (4-dic-2026, §10.6).** Las reglas de una vacante propia, con la versión de la vacante, para editarlas | — |
| `validatejobeligibility` (construido, §10.6) | Evalúa las reglas activas contra el perfil del candidato; devuelve **qué reglas incumple** (BR-ELIG-03). Respeta la invitación (BR-ELIG-10) y trata el dato ausente como incumplido (BR-ELIG-08) | — |
| `invitecandidate` | **Construido (4-dic-2026, §10.7).** El dueño invita a un candidato, saltándose **todas** las reglas activas para esa pareja (BR-ELIG-09 a 13) | ninguno (§10.7) |
| `revokeinvitation` | **Construido (§10.7).** Revoca sin efecto retroactivo (BR-ELIG-13) | — |
| `listjobinvitations` | **Construido (§10.7).** Las invitaciones vigentes de una vacante propia, por perfil opaco | — |
| `listmyeligibilityinvitations` | **Construido (§10.7).** Las vacantes publicadas a las que el candidato fue invitado (BR-VIS-08) | — |
| `checkcandidateseligibility` | **Construido (§10.7).** Qué reglas incumple cada uno de varios candidatos, para el dueño (BR-ELIG-12) | — |
| `manageapplicationquestions` | Configura las preguntas y su vínculo manual a un campo del perfil; diseñado en §10.9 junto a las bolsas de preguntas (BR-APPQ-10 a 14) | — |
| `suggestquestionlink` | Sugiere el vínculo por similitud de embeddings (BR-APPQ-04); **nunca** lo aplica: lo confirma el reclutador | — |

Las solicitudes de información adicional (BR-FUP) viven en `ats`, no aquí: son sobre una **postulación**, no sobre una vacante.

### 4.3 Ola 3: automatización

| Carpeta | Qué hace |
|---|---|
| `scheduletransition` y `canceltransition` | Programa, reprograma y cancela una transición; valida el orden cronológico de las cadenas (BR-JOB-12 a 20) |
| `executescheduledjobpostingtransitions` (existe) | Ejecuta las vencidas; si el estado ya no es el esperado, la **omite** (`SKIPPED`) y nunca fuerza (BR-JOB-16) |
| `archiveexpiredclosedjobpostings` (existe) | Archiva las `CLOSED` vencidas según `archivalDelayDays`, configurable y no escrita en el código (BR-JOB-06) |

## 5. Reglas de diseño que cruzan casos de uso

1. **Toda transición es compare-and-set.** El cambio de estado se escribe con `WHERE status = :esperado` (y la versión): el primero gana y el otro recibe `409 STALE_STATE`. Es lo que hace seguras a la vez la acción manual y los lotes de la Ola 3, y reutiliza los errores compartidos de `common` (`tdd/cv-module.md` §10.1).
2. **El dueño sale del token, nunca del cuerpo ni de la ruta.** Una vacante de otro reclutador **no existe** para quien no es su dueño: `404`, no `403` (no se confirma que exista).
3. **La elegibilidad es un filtro, no una puntuación** (BR-ELIG-06). `validatejobeligibility` no conoce `matching` ni le pasa nada; lo único en común es que ambos leen el perfil.
4. **El listado se filtra en SQL**, no en memoria: estado visible (BR-JOB-11) primero, después elegibilidad y excepción de invitación (BR-VIS-08). Un listado que primero trae todo y luego recorta no escala ni protege.
5. **Borrado lógico siempre** (BR-JOB-09): una vacante `DELETED` conserva su fila para no romper `Application`, `CompatibilityScore` ni el tracker del candidato, y las consultas por defecto la excluyen.
6. **Publicar es la puerta del score.** Una vacante `DRAFT` no es candidata a puntuarse ni a listarse (BR-JOB-06 y 11): `JobPostingPublished` es lo que habilita a `matching`.
7. **Eventos solo con identificadores** (ADR-0016, BR-DATA-01), en la misma transacción del cambio.

## 6. Evaluación de elegibilidad

`EligibilityEvaluator` es una función pura en `domain.service`. Para cada regla activa:

1. Si hay una invitación para el par `(candidato, vacante)`, **todas** se tratan como cumplidas (BR-ELIG-10).
2. Si el perfil no declara el dato que la regla necesita, **se incumple** (*fail-closed*, BR-ELIG-08) y el mensaje dice qué dato completar.
3. En otro caso se compara según el tipo. El operador está implícito en el `ruleType` (ADR-0007), así que cada tipo tiene su comparador y su validador de `criteria`:

| `ruleType` | Dato del perfil (de `cv`) | Comparación |
|---|---|---|
| `COUNTRY_OF_RESIDENCE` | país de residencia | pertenece a `allowedCountries` |
| `WORK_AUTHORIZATION` | países con autorización | contiene el país de la vacante, o el de `criteria` |
| `ACADEMIC_LEVEL` | nivel más alto declarado | `≥` el mínimo, según el orden del catálogo |
| `YEARS_OF_EXPERIENCE` | años de experiencia | `≥ minYears` |
| `MODALITY` | modalidad deseada | compatible con la de la vacante |
| `AVAILABILITY_SCHEDULE` | jornada preferida | coincide con la exigida |
| `LANGUAGE_PROFICIENCY` | idioma y nivel | `≥ minProficiency` en `language` |
| `RELOCATION_WILLINGNESS` | disposición a reubicarse | es verdadera |
| `SALARY_EXPECTATION` | expectativa con moneda y periodo | rango compatible, **en la misma moneda y periodo** (BR-MATCH-10); otra moneda cuenta como dato no comparable y, por BR-ELIG-08, como incumplida |

**La forma de `criteria` se valida por tipo antes de guardar la regla** (una regla mal formada rompería la evaluación en el momento de postular), con un validador por `ruleType` en la capa de aplicación. Resuelve la pregunta abierta de `data-model.md` §6.

## 7. Datos

Tablas de `job` (ADR-0027): `job_postings`, `job_requirements`, y en la Ola 2 `eligibility_rules`, `candidate_invitations`, `application_questions`; en la Ola 3 `job_posting_scheduled_transitions`. Las definiciones están en `data-model.md` (§4.6, §4.11, §4.13 a §4.15) y en `03-lld.md` §4 (`job_requirements`).

Pendientes que este diseño exige, a incorporar al modelo con el sub-paso que los use:

| # | Qué | Por qué |
|---|---|---|
| J1 | ✅ `version bigint` en `job_postings` | Bloqueo optimista y *compare-and-set* (§5, regla 1) |
| J2 | `job_postings` **sin** columnas de embedding | Los vectores son de `matching` (`data-model.md` §4.7.1); `job` solo emite los eventos que mantienen la copia `published` |
| J3 | ✅ `job_requirements`, con columnas por tipo en vez de `criteria jsonb` (§10.1) | Estaba solo en el LLD, no en `data-model.md` (hallazgo D9 de la revisión) |

## 8. API

Rutas de ejemplo; el contrato lo genera springdoc (ADR-0010). Heredan convenciones, sobre de error, `STALE_STATE` y `VALIDATION_FAILED` de `cv` y `common`.

| Método y ruta | Caso de uso | Límite | Errores clave |
|---|---|---|---|
| `POST /api/v1/job/postings` | `createjobposting` | escritura | 400, 403 `FORBIDDEN_CAPABILITY` |
| `GET`/`PUT /api/v1/job/postings/{id}` | `getjobposting`, `updatejobposting` | lectura / escritura | 404, 409 `STALE_STATE` / `INVALID_STATE` |
| `PUT /api/v1/job/postings/{id}/requirements` | `managejobrequirements` | escritura | 400, 404 |
| `POST /api/v1/job/postings/{id}/transitions` `{to}` | `transitionjobposting` | escritura | 409 `INVALID_TRANSITION` / `STALE_STATE`, 400 si falta un requisito para publicar |
| `PUT /api/v1/job/postings/{id}/accepting-applications` y `…/recruiting-stage` | los dos `set…` | escritura | 404, 409 |
| `GET /api/v1/job/postings?scope=OPEN\|MINE` | `listjobpostings` | lectura | 400 (`scope` desconocido, `page` negativa, `size` fuera de 1 a 50), 403 `FORBIDDEN_CAPABILITY`; paginación `page`, `size` |

| `GET`/`PUT /api/v1/job/postings/{id}/eligibility-rules` | `geteligibilityrules`, `manageeligibilityrules` | lectura / escritura | 400, 404, 409 `STALE_STATE` / `INVALID_STATE`; postular sin cumplirlas es `422 NOT_ELIGIBLE` en `ats` |

Las rutas restantes de la Ola 2 y 3 se concretan al empezarlas. Las pantallas HTMX (`/app/jobs/**`) se construyen una vez con el flujo completo de cada ola, no por endpoint; las de la Ola 1 están en §10.3.

## 9. Pruebas

- **Máquina de estados:** una prueba exhaustiva de **todos** los pares `(origen, destino)`: los válidos pasan y los demás fallan con `INVALID_TRANSITION`. Es la regla más fácil de romper sin darse cuenta.
- **Concurrencia:** con Postgres real, dos transiciones simultáneas desde el mismo estado tienen exactamente un ganador; lo mismo manual contra lote en la Ola 3.
- **Autorización:** el dueño y nadie más actúa sobre su vacante; la de otro es `404`; una cuenta sin capacidad de reclutador recibe `403`.
- **Visibilidad:** cada estado contra cada tipo de usuario (§3.1), incluida la excepción de invitación.
- **Elegibilidad (Ola 2):** una tabla de casos por `ruleType`, con dato ausente, invitación y moneda distinta; y una prueba de que **ninguna** regla altera nada que lea `matching` (BR-ELIG-06).
- **Contrato con `cv`:** que `validatejobeligibility` usa solo la lectura pública de `cv`.
- **Privacidad:** los eventos y los logs sin datos del reclutador ni del candidato (BR-DATA-01).
- **Mutación (PIT):** sobre el evaluador y la máquina de estados, igual que en `auth` y `cv`.

## 10. Orden de entrega (Ola 1)

| Sub-paso | Entrega | Depende de |
|---|---|---|
| 1 | ✅ Migración de `job_postings` (con J1; `closed_at` ya está en el modelo) y `job_requirements`; dominio y máquina de estados con su prueba exhaustiva | `cv` sub-paso 1 (ya hecho) |
| 2 | ✅ `createjobposting`, `updatejobposting`, `getjobposting` y el controlador JSON | 1 |
| 3 | ✅ `managejobrequirements` (habilidades en texto libre hasta ADR-0019) | 1, ADR-0019 (enlace de habilidades; hasta entonces, texto libre) |
| 4 | ✅ `transitionjobposting`, `setacceptingapplications`, `setrecruitingstage` y sus eventos | 2 |
| 5 | ✅ `listjobpostings` con el filtro de visibilidad en SQL (§10.3) | 4 |
| 6 | ✅ `getjobsignals` para `matching` (la lectura; el consumo en `matching` es TD-028) | 3, TDD de `matching` |

### 10.1 Sub-pasos 1 a 4 y 6: qué se construyó y en qué se desvió de este documento

Se construyó la vacante con su ciclo de vida manual de punta a punta: migración, dominio, ocho casos de uso, el controlador JSON y la lectura para `matching`. Decisiones que la primera versión no tenía:

- **La máquina de estados es una tabla con iniciador.** `JobStatus.canMoveTo(destino, iniciador)` distingue `OWNER` de `SYSTEM`: `CLOSED → ARCHIVED` existe pero solo la dispara el sistema (BR-JOB-14), así que pedirla por la API da `409 INVALID_TRANSITION`. La prueba recorre los 50 pares `(origen, destino, iniciador)` y solo pasan los seis de §3.1.
- **Dos errores nuevos en `common`.** `INVALID_TRANSITION` (el par no existe o no lo puede hacer quien lo pide) e `INVALID_STATE` (editar una archivada, pausar las postulaciones de una cerrada). Ambos son 409 y distintos de `STALE_STATE`: volver a leer y reintentar no los arregla.
- **Toda escritura es *compare-and-set* sobre la versión**, y la versión sube con **cada** cambio (datos, requisitos, estado, ejes). Pedir lo que ya está guardado no sube la versión ni emite evento (BR-MATCH-03). Dos cierres simultáneos tienen exactamente un ganador, con Postgres real.
- **Publicar exige una habilidad o una formación** (BR-JOB-02 lo dice así; §3 decía «un requisito estructurado» a secas). Solo años de experiencia o un idioma no alcanzan, porque no bastan para puntuar. La regla vale también para seguir publicada: reemplazar los requisitos de una vacante publicada por un conjunto sin habilidad ni formación es `400`.
- **`job_requirements` con columnas por tipo, no `criteria jsonb`** (resuelve J3). El conjunto de tipos es cerrado y pequeño, y un `CHECK` por tipo hace que la base rechace un requisito mal formado o con columnas de otro tipo. El modelo genérico del ADR-0007 sigue siendo el de las reglas de elegibilidad, que sí es un catálogo abierto a crecer.
- **Eventos con identificador y versión, sin contenido.** `job.posting_published`, `_closed`, `_reopened`, `_archived`, `_deleted`, `_updated` y `job.recruiting_stage_changed`, con el tipo de agregado `JOB_POSTING` para que el orden de entrega sea por vacante. Un borrador no emite nada: `matching` solo se entera al publicar (§5, regla 6). Pausar las postulaciones no emite: no cambia el contenido ni el score.
- **La lectura de una vacante ajena responde `404` también a quien no es candidato**, no `403`: un `403` confirmaría que la vacante existe (§5, regla 2). Un candidato recibe además un contrato más corto, sin versión, etapa, fechas de gestión ni quién la escribió.
- **`getjobsignals` entrega todo lo que no es borrador ni eliminada**, con su estado. Una cerrada o archivada sigue teniendo señales para que los scores ya calculados se puedan explicar; `matching` decide qué hacer con cada estado.

### 10.2 La puerta de publicar (D1, TD-030)

Pasar a `PUBLISHED`, sea desde borrador o reabriendo una cerrada, cruza una puerta (`PublishingGate`) que mira la confianza en la cuenta y cuántas vacantes publicadas tiene ya (BR-JOB-22). Decisiones:

- **La verificación es de `auth`, no de `job`.** Es un atributo de la cuenta junto a sus capacidades (`accounts.recruiter_verification`, BR-ACCT-10) y `job` la pregunta por el caso de uso `getrecruiterverification`, con un puerto propio y un enumerado propio (ARCH-04). El `RecruiterProfile` de `cv` (Ola 3) es el perfil público de la cuenta y no es el lugar de la confianza: no existe aún, y la verificación debe funcionar antes que él.
- **Tres motivos, tres códigos**, porque el cliente reacciona distinto: `403 RECRUITER_NOT_VERIFIED` (sin verificar y en su tope: verificarse lo sube), `403 RECRUITER_SUSPENDED` y `429 QUOTA_EXCEEDED` (verificada y en su tope: cerrar una libera cupo), como el LLD §438.
- **Solo cuentan las `PUBLISHED`.** Cerrar libera el cupo, que es lo que el reclutador espera, y reabrir una cerrada pasa por el mismo tope: si no, cerrar y reabrir sería una forma de saltárselo.
- **El recuento toma un candado de transacción por reclutador** (`pg_advisory_xact_lock`). Sin él, dos publicaciones simultáneas de la misma cuenta contarían ambas «una menos que el tope» y pasarían las dos. Es por cuenta, así que no frena a otros reclutadores. La prueba de punta a punta repite la carrera en 25 rondas, porque una sola casi nunca alcanza una ventana de milisegundos (con el candado quitado falla en la ronda 4).
- **Los topes son configuración** (`jobseeker.job.publishing.*`, 2 y 100 por defecto) y se rechaza al arrancar una política incoherente (verificarse no puede empeorar la cuenta).
- **La puerta va después de validar la transición**: un publicar inválido (sin habilidad, par que no existe) se dice antes que el tope, para no revelar el cupo.
- **Ante la duda no se publica**: una cuenta que `auth` no reconoce como reclutadora activa se trata como suspendida.

**Quién verifica:** un operador, por `PUT /api/v1/admin/recruiters/{id}/verification` (`auth`, `reviewrecruiter`, BR-ACCT-11), con auditoría. Es **revisión manual**: la vía automática por correo corporativo verificado (REQ-R-10) necesita un proveedor de correo (ADR-0022) y queda para después. **Lo que esto no cierra:** que las sugerencias de candidatos exijan `VERIFIED` más la cuota diaria de perfiles vistos (REQ-R-10, REQ-R-11): las sugerencias aún no existen y es TD-033.

**Pendiente de esta ola:** el consumo de `getjobsignals` en `matching` (`JobSignals`, `job_embeddings`; TD-028); y el procedimiento que verifica a un reclutador (TD-032), porque la puerta de publicar de §10.2 ya funciona pero hoy nadie pasa una cuenta a `VERIFIED`.

La Ola 2 empieza por `manageeligibilityrules` y `validatejobeligibility` (que ya tienen carpeta), después la invitación y por último las preguntas; la Ola 3, por el archivado.

### 10.3 `listjobpostings` y las pantallas de vacantes (28-nov-2026, TD-050)

Sin ellas, las pantallas de postulación y pipeline de `ats` existían pero no se llegaba a ellas desde el navegador (TD-050). Se construyó lo mínimo para que un candidato postule y un reclutador llegue a su pipeline sin la API; crear y editar vacantes llegó después (§10.4).

- **`listjobpostings`, dos listados con su capacidad.**
  - `OPEN`: el general del candidato (BR-JOB-11). Solo `PUBLISHED` y `CLOSED`, las publicadas primero y cada grupo de la publicación más reciente a la más vieja. Excluye las vacantes propias de quien lo pide: una cuenta con las dos capacidades no puede postular a ellas (BR-ACCT-05) y ya las ve en el suyo.
  - `MINE`: las propias en cualquier estado salvo eliminada, de la más nueva a la más vieja.

  Cada uno exige su capacidad (`403` si falta, BR-ACCT-04). El filtro va en el SQL (§5, regla 4) y la paginación desempata por `id`, para que una página no repita ni salte filas. El filtro por elegibilidad (BR-ELIG-04) y la invitación (BR-VIS-08) son de la Ola 2: hoy no hay reglas, así que no filtran nada.
- **API.** `GET /api/v1/job/postings?scope=OPEN|MINE&page&size`, con `size` de 1 a 50 y el sobre paginado de la convención. Cada fila es un resumen sin descripción ni requisitos; los campos de gestión (etapa de reclutamiento, última edición) solo van en `MINE` (BR-VIS-03).
- **Pantallas** (las mismas convenciones que las de `cv` y `ats`: CSRF en la cabecera, CSP sin estilos ni scripts en línea, los rechazos como `422` que solo reemplazan la zona de errores):
  - `/app/jobs`: el listado del candidato. Las cerradas van marcadas y la pausa de postulaciones se avisa (BR-JOB-10).
  - `/app/jobs/{id}`: el detalle, con requisitos en español (los niveles de formación con las mismas palabras del perfil del candidato). Al dueño le muestra el enlace al pipeline y nunca el botón de postular.
  - `/app/jobs/mine`: «Mis vacantes» del reclutador, con el enlace al pipeline salvo en un borrador.
  - Los dos listados se enlazan desde el inicio.
- **Postular desde el detalle.** El botón solo aparece si la vacante está publicada, recibe y no es propia; `ats` lo vuelve a comprobar al enviar, porque entre pintar y enviar puede cambiar. El formulario lleva una clave de idempotencia nueva en cada pintado, así que un doble clic devuelve la misma postulación. Lo atiende `tracker` (`POST /app/jobs/{id}/application`), que llama a `submitapplication` de `ats` igual que la API: `job` solo pinta. Cada rechazo es un mensaje en español; si falta algo para postular, la lista de lo que falta con el enlace a la pantalla donde se completa.

### 10.4 Crear y gestionar vacantes en la web (30-nov-2026)

**No hay casos de uso nuevos:** son adaptadores de entrada sobre los mismos de la API, así que la capacidad, la propiedad, la versión, la máquina de estados, el tope de publicación y las métricas son los mismos. Con ellas no queda ninguna acción del reclutador sobre su vacante que exija la API.

| Ruta | Qué hace |
|---|---|
| `GET /app/jobs/new` · `POST /app/jobs` | El formulario y la creación del borrador; al crearlo lleva a su gestión |
| `GET /app/jobs/{id}/manage` | La pantalla de gestión: datos, requisitos, estado y acciones. Solo para quien la gestiona; para cualquier otra cuenta no existe (`404`) |
| `PUT /app/jobs/{id}/details` | Guarda los datos |
| `POST /app/jobs/{id}/requirements` · `DELETE …/requirements/{posición}` | Añade o quita **un** requisito. El caso de uso reemplaza la lista entera: el adaptador la arma a partir de la guardada y manda la versión que se estaba viendo |
| `POST /app/jobs/{id}/transitions` | Publicar, cerrar o reabrir (las que la máquina permite al dueño) |
| `PUT /app/jobs/{id}/accepting` · `PUT …/stage` | Pausar o reanudar postulaciones (BR-JOB-10) y la etapa (BR-JOB-04), solo publicada |
| `DELETE /app/jobs/{id}` | Eliminar un borrador o una archivada (BR-JOB-09); vuelve a «Mis vacantes» |

- **Sin JavaScript propio** (CSP estricta): cada tipo de requisito tiene su formulario, para no enviar campos de otro tipo; eliminar pide un segundo clic dentro de un desplegable.
- **Versión en cada formulario.** Un cambio hecho en otra pestaña responde `409` y se pide recargar: nunca se pisa.
- Los rechazos (`422`: datos inválidos, transición o estado que no lo permite, publicación negada por BR-JOB-22) y el `409` solo reemplazan la zona de avisos, así que lo escrito no se pierde.
- La ruta de gestión es `/manage` y no `/edit` porque no solo edita.
- Las posiciones de los requisitos son las de la lista que se está viendo; si cambió, la versión ya no coincide y no se quita otro.

### 10.5 Búsqueda de vacantes (30-nov-2026, ADR-0023)

- **`searchjobpostings`:** exige la capacidad de candidato y busca en el mismo universo que el listado general (BR-JOB-11, BR-ACCT-05). Valida texto (hasta 200 caracteres), país, salario (con moneda y periodo, BR-MATCH-10) y página. **No tiene transacción propia:** el vector de la consulta es una llamada HTTP.
- **`JobSemanticRankingPort`:** los vecinos por significado; lo implementa `matching` (`rankjobsbyquery`). Sin respuesta, la búsqueda es por texto y `semantic` es falso.
- **Una sentencia SQL:** visibilidad y filtros, coincidencias por texto o trigramas, vecinos, fusión RRF y paginación con el total.
- **API:** `GET /api/v1/job/postings/search`.
- **Pantalla:** el formulario está en `/app/jobs` y es un `GET`, así que el resultado se puede enlazar y recargar. Sin texto ni filtros es el listado de siempre. La moneda y el periodo sin un importe no filtran.
- **Límite de tasa:** política `search` para la API y para `/app/jobs` con texto.
- **Configuración:** `jobseeker.job.search.typo-threshold` y `jobseeker.matching.search.*`, con los valores iniciales de ADR-0023.

### 10.6 Reglas de elegibilidad (4-dic-2026, Ola 2)

- **Dominio.** `EligibilityRule` con criterios explícitos por tipo (no un mapa libre): el constructor rechaza un criterio de otro tipo y `EligibilityRules.of` valida el conjunto (hasta 20, una por tipo salvo idioma, una por idioma; hasta 50 países). En la base es `criteria jsonb` (ADR-0007), así que un tipo nuevo no pide migración. `EligibilityEvaluator` devuelve las incumplidas con su posición, el motivo (`MISSING_DATA`, `NOT_COMPARABLE`, `NOT_MET`) y si ocultan la vacante.
- **Desvíos de la tabla de §6:**
  - `WORK_AUTHORIZATION` lleva su país en la regla; no usa el de la vacante, que es opcional.
  - `MODALITY` lleva la lista de modalidades que acepta el reclutador. «Compatible» no estaba definido.
  - `SALARY_EXPECTATION` es un tope (`maxAmount`, moneda, periodo): se cumple si el mínimo que pide el candidato no lo supera. Otra moneda o periodo es `NOT_COMPARABLE` (BR-MATCH-10, BR-ELIG-08).
  - `RELOCATION_WILLINGNESS` nunca es `MISSING_DATA`: en `cv` es `not null default false`, así que no declararla vale «no».
- **Sin evento.** `JobEligibilityRuleChanged` no se publica. Las reglas no tocan el score (BR-ELIG-06), nadie lo consume, y no son retroactivas (BR-ELIG-07), así que no hay nada que recalcular. Cambiarlas sí avanza la versión de la vacante.
- **Datos del candidato.** `CvCandidateFacts` (adaptador hacia `cv`) usa `getprofilesnapshot`. Los años son la unión de los periodos de experiencia sin contar dos veces los solapados. El nivel es el más alto **terminado**.
- **Visibilidad en SQL (§5, regla 4).** `EligibilitySql.VISIBLE_TO_VIEWER` es un predicado constante (ADR-0032). Los datos del candidato van como un parámetro JSON. Lo usan el listado general, su total y la búsqueda. Una invitación vigente lo salta (BR-VIS-08). `JdbcEligibilityTest` comprueba que el SQL decide igual que el evaluador para cada tipo y una matriz de perfiles.
- **Ficha y postulación.** La ficha de una vacante que una regla le oculta es `404`, como si no existiera. Postular a ella también da `404`. Incumplir sin ocultar da `422 NOT_ELIGIBLE`, con el tipo y el motivo de cada regla en `details`. Se comprueba antes que la preparación del candidato (BR-CAND-01). `ats` lo recibe por `JobEligibilityResult`, solo con tipos simples (ARCH-04).
- **Pantallas.** En `/app/jobs/{id}/manage` se añaden, activan, desactivan y quitan reglas, con un formulario por tipo. Al postular, cada regla incumplida dice qué completar y dónde. La re-invitación de `ats` no salta las reglas: solo lo hace la invitación directa (§4.2).
- **Tablas.** Se crea `candidate_invitations`, por cuenta del candidato, no por `candidate_profile_id`. Es lo que conoce la sesión, y el perfil puede no existir todavía. La usa el filtro de visibilidad; su gestión llega con `invitecandidate`.

### 10.7 Invitación directa (4-dic-2026, Ola 2)

- **Quién se puede invitar.** Un perfil que se le mostró al reclutador como sugerido para esa vacante y que sigue descubrible: la misma comprobación que «solicitar contacto» (BR-VIS-12). Por eso invitar empieza en `ats` (`grantdirectinvitation`). `ats` resuelve al candidato con `matching` (`resolvesuggestedcandidate`) y llama a `invitecandidate` de `job`, que no puede depender de `matching` (ciclo de módulos). `job` comprueba que la vacante es del reclutador (BR-ELIG-11) y que está publicada: en otro estado nadie postula.
- **La tabla guarda la cuenta y el perfil.** La cuenta es la que postula y la que filtra el listado. El perfil es lo que conoce el reclutador: con él lista y revoca sin depender de que siga «mostrado», que caduca a los 90 días.
- **Idempotente.** Invitar dos veces devuelve la vigente sin avisar de nuevo. Revocar marca `revoked_at`, y después se puede volver a invitar.
- **Aviso y correo.** `ELIGIBILITY_INVITATION`, categoría `INVITATIONS` de ADR-0022, por `notifyaccount` de `auth`. Revocar no avisa. Invitar y revocar quedan en la auditoría (`ELIGIBILITY_INVITATION_GRANTED`/`REVOKED`).
- **Sin evento `CandidateInvited`.** Nadie lo consume y el score no cambia (BR-ELIG-06), igual que las reglas (§10.6).
- **BR-ELIG-12.** La lista de sugeridos de `matching` lleva, por candidato mostrado, las reglas que incumple y si ya está invitado. `checkcandidateseligibility` lee las reglas y las invitaciones una vez por página. Nunca reordena ni puntúa. En la pantalla, junto a «Solicitar contacto», aparece «Invitar pese a las reglas» cuando incumple alguna.
- **Candidato.** La vacante oculta aparece en su listado (BR-VIS-08, §10.6). Además, «Invitaciones» de `tracker` muestra sus invitaciones directas con enlace a la vacante, desde donde postula como siempre.
- **API.** `POST /api/v1/ats/jobs/{jobId}/eligibility-invitations` (201 nueva, 200 ya existía). `GET /api/v1/job/postings/{id}/invitations`. `DELETE /api/v1/job/postings/{id}/invitations/{candidateProfileId}`. `GET /api/v1/job/invitations/mine`. En la web: el botón de la tarjeta del sugerido, y la sección «Invitaciones directas» de `/app/jobs/{id}/manage`, donde se revoca.
- **No cubierto.** Invitar a quien ya postuló o a un candidato pasado: la re-invitación de `ats` (BR-VIS-10) sigue sin saltar reglas.

### 10.8 Enlace de los requisitos a la taxonomía (08-dic-2026, ADR-0019)

El diseño completo está en `tdd/cv-module.md` §10.9; aquí, lo que toca a `job`.

- Al guardar un requisito de habilidad, `job` pide el enlace a `resolveskills` de `cv` desde un adaptador de salida (`out/cv`) y lo guarda en `job_requirements` (`skill_id`, `skill_link_method`, `skill_taxonomy_version`), en la misma transacción. El nombre escrito por el reclutador no cambia.
- `skill_id` sigue sin clave foránea: `skills` es de `cv` y el ADR-0027 no cruza claves entre contextos. Un concepto nunca se borra (se marca `OBSOLETE`), así que el enlace no puede quedar colgando.
- El adaptador es `out/cv/CvSkillLinks` (un componente, como `CvCandidateFacts`, porque solo un adaptador puede tocar otro módulo) y traduce el enlace de `cv` a `RequirementSkillLink`, propio de `job`. Solo los requisitos de tipo habilidad se mandan a enlazar.
- Un consumidor de `skills.taxonomy_imported` re-enlaza los requisitos por lotes de 500 (`jobseeker.job.taxonomy.relink-batch-size`) con `relinkjobrequirements`, por clave e idempotente. **No** emite eventos de vacante: el puntaje aún compara por texto (TD-038) y re-enlazar no debe recalcular nada.
- La búsqueda de vacantes (§10.5) y la elegibilidad no usan el enlace.

### 10.9 Preguntas de postulación y sus bolsas (diseño, 08-dic-2026, Ola 2)

**Diseño, no construido.** Cubre BR-APPQ-01 a 14. El responsable decidió el 08-dic-2026 que, además de las preguntas que escribe el reclutador, el sistema ofrece una **bolsa de preguntas estándar** (semilla más operadores, BR-APPQ-10), que añadir una pregunta de una bolsa la **copia** a la vacante (BR-APPQ-11) y que las preguntas guardadas viven en la **bolsa de la empresa** o, sin empresa, en una **bolsa personal** (BR-APPQ-12). La parte de `ats` y `tracker` (formulario, envío, pipeline) está en `tdd/ats-tracker-modules.md` §10.6.

**Dominio (`job`).**

- `ApplicationQuestion`, hija de `JobPosting` como `EligibilityRule`: tipo, texto (hasta 500 caracteres), obligatoria, opciones, vínculo opcional a un campo del perfil (`ProfileField` + parámetro) con su origen (`MANUAL` o `AI_SUGGESTED_ACCEPTED`), y de dónde se copió (`STANDARD` o `SAVED` con el id; nulo si la escribió en la vacante). Límites: hasta 20 por vacante; las de opción llevan de 2 a 10 opciones distintas; los mismos que los follow-ups (`tdd/ats-tracker-modules.md` §10.5), así que el validador de tipos y opciones es uno solo.
- `ApplicationQuestions.of` valida el conjunto y se reemplaza entero con la versión de la vacante (*compare-and-set*, como las reglas de §10.6). Se puede cambiar en `DRAFT`, `PUBLISHED` y `CLOSED` (BR-APPQ-01); en `ARCHIVED`, `409 INVALID_STATE`.
- **El vínculo fija el formato** (BR-APPQ-14). Una pregunta vinculada no guarda opciones propias: las toma del catálogo del campo, así que nunca hay una opción que el perfil no pueda tener.

| `ProfileField` | Parámetro | Formato | Valor prellenado (de `cv`, vía `CandidateFactsPort`) |
|---|---|---|---|
| `YEARS_OF_EXPERIENCE` | — | número | los años de §10.6 (unión de periodos) |
| `SKILL` | el nombre de la habilidad | sí/no | sí si la declaró (misma clave `SkillNames.key` que `matching`) |
| `LANGUAGE_PROFICIENCY` | código de idioma | opción (MCER y `NATIVE`) | su nivel en ese idioma |
| `ACADEMIC_LEVEL` | — | opción (catálogo de niveles) | el más alto **terminado**, como §10.6 |
| `DESIRED_MODALITY` | — | opción múltiple (`REMOTE`, `HYBRID`, `ONSITE`) | la que declaró |
| `PREFERRED_WORK_SCHEDULE` | — | opción | la que declaró |
| `RELOCATION_WILLINGNESS` | — | sí/no | su respuesta (`false` si no la declaró, como §10.6) |
| `SALARY_EXPECTATION` | — | número, en la moneda y el periodo de la vacante | su mínimo **solo si** está en la misma moneda y periodo (BR-MATCH-10); si no, se pregunta |
| `COUNTRY_OF_RESIDENCE` | — | opción (catálogo de países) | su país |
| `WORK_AUTHORIZATION` | código de país | sí/no | sí si declaró autorización en ese país |

Sin dato, la pregunta se hace como si no tuviera vínculo (BR-APPQ-07). El prellenado es una función pura (`AnswerPrefiller`, `domain.service`) para que el formulario y el envío den siempre el mismo valor.

**La bolsa estándar (BR-APPQ-10).**

- Tabla `standard_questions`: `key` estable, categoría, tipo, texto, opciones, campo vinculado (sin parámetro: el reclutador lo completa al copiarla, por ejemplo el idioma), `active`, `origin` (`SEED` u `OPERATOR`) y `version`.
- **Semilla por migración.** Cada versión de la semilla es una migración de `job` con `insert … on conflict (key) do nothing`: una semilla nueva añade preguntas, nunca pisa una que un operador editó. Contenido inicial (unas 12): años de experiencia, expectativa salarial, modalidad, jornada, reubicación, nivel académico, país, autorización de trabajo e idioma (vinculadas), y fecha posible de inicio, motivación y enlace a portafolio (sin vínculo).
- **Operadores.** `managestandardquestions` crea, edita y retira (`active = false`; nunca se borra, porque las copias recuerdan su origen). Cada cambio va a la auditoría (`STANDARD_QUESTION_CREATED`/`UPDATED`/`RETIRED`, sin el texto, BR-DATA-01) y lleva *compare-and-set* por `version`. Pantalla `/app/operator/standard-questions`, con la misma comprobación de operador que `/app/operator/recruiters`.
- Los reclutadores solo leen las activas (`liststandardquestions`).

**Las preguntas guardadas (BR-APPQ-12).**

- Tabla `saved_questions`: los mismos campos que una pregunta de vacante, más `company_id` (nulo en la bolsa personal), `owner_account_id` (quien la guardó, o el dueño de la bolsa personal) y `version`.
- **Quién ve cuál.** Un reclutador ve su bolsa personal si no tiene empresa activa, o la de su empresa activa si la tiene. La empresa la da `SuccessionPort.plan(...).companyId()`, como en `getrecontactscope`. Todo miembro activo usa, edita y retira las de su empresa: ADR-0024 no tiene roles. La auditoría guarda quién lo hizo (`SAVED_QUESTION_…`).
- **Al unirse a una empresa** las personales pasan a la empresa. `auth` no emite hoy un evento al aprobar una pertenencia: se añade `company.member_joined` (cuenta y empresa, sin datos personales) a `reviewcompanymembership`. Un consumidor de `job` (`movesavedquestionstocompany`) pone el `company_id`; es idempotente porque solo toca las que siguen sin empresa.
- **Al dejarla** (`company.member_left`, que ya existe) no se mueve nada: las de la empresa se quedan en ella y el reclutador deja de verlas.
- **Al anonimizar una cuenta** se borran sus preguntas personales. El texto es suyo y puede tener datos; las de la empresa se conservan, porque son de la empresa.
- Hasta 200 por bolsa (`jobseeker.job.questions.saved-limit`).

**Casos de uso.** `manageapplicationquestions` (reemplaza el conjunto, con la versión), `getapplicationquestions` (para el dueño, con la versión), `liststandardquestions`, `managestandardquestions` (operador), `listsavedquestions`, `managesavedquestions`, `movesavedquestionstocompany` (consumidor), `suggestquestionlink` y, para `ats` y `tracker`, `prefillapplicationform`. Este último devuelve las preguntas de una vacante publicada con el valor prellenado para un candidato y una **huella del formulario**: un *hash* de las preguntas, que el envío debe repetir (BR-APPQ-13). Copiar de una bolsa no es un caso de uso aparte: la pantalla lee la bolsa y manda la copia dentro del conjunto, con su origen. `job` comprueba que ese origen existe y es visible para quien guarda.

**La sugerencia del vínculo (BR-APPQ-04).**

- `job` no puede depender de `matching` (ciclo, §10.7). Por eso define `QuestionFieldSuggestionPort` y lo implementa `matching`, como `JobSemanticRankingPort` (§10.5). `matching` ya tiene el cliente de Ollama, el modelo de ADR-0018 y su versión.
- Cómo funciona: se calcula el vector del texto de la pregunta y se compara con los de una descripción fija de cada campo. Las descripciones van en español y en inglés, en un recurso versionado; sus vectores se calculan una vez por modelo y se guardan en memoria. Se devuelven hasta 3 campos por encima de `jobseeker.matching.question-link.min-similarity`.
- Ese umbral es **provisional por modelo**, como los de experiencia (§15 de `tdd/matching-module.md`). Al construirlo se registra como deuda calibrarlo con un conjunto etiquetado de preguntas.
- **Nunca se aplica sola.** El reclutador la acepta y entonces el origen queda `AI_SUGGESTED_ACCEPTED`. Sin Ollama o con error, no hay sugerencia y la pantalla lo dice; nunca bloquea guardar.
- Solo se sugiere para preguntas **sin vínculo**, sea cual sea su tipo. Aceptar cambia el tipo al del campo (BR-APPQ-14). La pregunta es texto del reclutador, no del candidato, así que no se pasa por la redacción de datos personales de ADR-0017.

**Bandera.** `application-questions` (ADR-0033, nace `OFF`) controla **configurar**: las pantallas y la API de escritura del reclutador y de los operadores. El formulario del candidato siempre respeta las preguntas que ya tenga una vacante, así que apagarla no rompe procesos en curso.

**API.**

| Método y ruta | Caso de uso |
|---|---|
| `GET`/`PUT /api/v1/job/postings/{id}/questions` | `getapplicationquestions`, `manageapplicationquestions` |
| `GET /api/v1/job/standard-questions` | `liststandardquestions` |
| `GET`/`POST /api/v1/job/saved-questions`, `PUT`/`DELETE …/{id}` | `listsavedquestions`, `managesavedquestions` |
| `POST /api/v1/job/question-link-suggestions` `{prompt}` | `suggestquestionlink` (política de escritura, porque llama al modelo) |
| `GET`/`POST /api/v1/admin/standard-questions`, `PUT …/{id}`, `POST …/{id}/retirement` | `managestandardquestions` (operador) |

**Pantallas.** Una sección «Preguntas de postulación» en `/app/jobs/{id}/manage`, con un formulario por tipo, como las reglas, y sin JavaScript propio. Ofrece tres acciones: «Añadir de la bolsa» (estándar y guardadas, por categoría), «Guardar en la bolsa» sobre una pregunta de la vacante y «Sugerir vínculo» sobre una pregunta sin vínculo. El formulario del candidato y las respuestas en el pipeline son de `ats` y `tracker`.

**Orden de entrega.**

| Sub-paso | Entrega |
|---|---|
| 1 | ✅ Preguntas de la vacante: migración, dominio, `manageapplicationquestions`, `getapplicationquestions`, API, sección de la pantalla y bandera (08-dic-2026, ver abajo) |
| 2 | ✅ Bolsa estándar: migración con la semilla, `liststandardquestions`, `managestandardquestions` y la pantalla del operador (08-dic-2026, ver abajo) |
| 3 | ✅ Preguntas guardadas: `saved_questions`, sus casos de uso, `company.member_joined` en `auth` y el consumidor (08-dic-2026, ver abajo) |
| 4 | ✅ `prefillapplicationform`, el formulario y el envío con respuestas (`tdd/ats-tracker-modules.md` §10.6; 08-dic-2026, ver abajo) |
| 5 | ✅ La sugerencia del vínculo (`matching` implementa el puerto; 08-dic-2026, ver abajo) |
| 6 | ✅ Carga de archivo para preguntas y follow-ups (ADR-0021; 09-dic-2026, ver abajo) |

**Sub-paso 1, construido (08-dic-2026).** Desvíos respecto a lo de arriba:

- **Sin origen todavía.** `origin_kind` y `origin_id` llegan con las bolsas (sub-pasos 2 y 3), con su migración. Guardarlos antes obligaría a aceptar del cliente un origen que nadie comprueba, o a perderlo al reenviar el conjunto. (Llegaron con el sub-paso 2.)
- **El validador no se comparte aún con `ats`.** `ApplicationQuestions` usa los mismos límites que los follow-ups, pero es propio de `job`. Se unifica en el sub-paso 4, cuando `ats` necesite el mismo normalizador para las respuestas: entonces se sabe qué parte es realmente común. **Resuelto en el sub-paso 4:** lo común era el normalizador de **respuestas** (`AnswerValues` en `ats`); la validación de las preguntas sigue siendo de cada módulo.
- **`mapping_source` es nulo sin vínculo.** `data-model.md` lo pedía `NOT NULL DEFAULT 'MANUAL'`, pero un origen sin vínculo no significa nada; `ck_aq_link` exige que vayan juntos.
- **La base repite la forma.** Hay un `CHECK` por tipo y vínculo. La primera prueba contra Postgres encontró que un `CHECK` que da nulo deja pasar la fila: cada rama da ahora verdadero o falso. `FILE_UPLOAD` entró en el `CHECK` con el sub-paso 6.
- **El tipo de una vinculada se puede omitir.** Lo pone el campo; uno distinto es `400 TYPE_NOT_FOR_FIELD`. También son `400` la misma pregunta dos veces y dos preguntas por el mismo dato del perfil (`DUPLICATE`).
- **La bandera.** Con ella apagada para la cuenta, `PUT` es `404` y la pantalla muestra las preguntas sin poder cambiarlas. `GET` dice si se pueden cambiar (`configurable`).
- **Pantalla.** La sección está en `/app/jobs/{id}/manage`, con dos formularios: «Pregunta propia» (una opción por línea) y «Pregunta que se prellena desde el perfil». Cada pregunta tiene «Subir» y «Quitar». Las rutas son `POST /app/jobs/{id}/questions`, `PUT …/{posición}/up` y `DELETE …/{posición}`. El armado de la pantalla pasó a `ManagePage`, que comparten el controlador de gestión y el de preguntas, para que cada cambio repinte la pantalla entera con la versión nueva.

**Sub-paso 2, construido (08-dic-2026).** Desvíos y precisiones respecto a lo de arriba:

- **Semilla de 13 preguntas**, en la misma migración que crea la tabla: las 12 del diseño más «¿Has trabajado con la habilidad que pide la vacante?» (`SKILL`). Ninguna pregunta sobre edad, género ni categorías protegidas. Una prueba contra Postgres comprueba que cada pregunta de la semilla pasa las mismas reglas que una de operador.
- **La misma migración añade el origen** a `application_questions`. El origen de la fila de la bolsa es `source` (`SEED`/`OPERATOR`), no `origin`, para no confundirlo con el de una copia.
- **El origen se comprueba al guardar el conjunto.** Un `originId` `STANDARD` tiene que existir en la bolsa, activo o retirado: una copia antigua se reenvía con todo el conjunto. Uno que no existe, o uno `SAVED` (hasta el sub-paso 3), es `400 UNKNOWN` en `questions[i].originId`.
- **Retirar se puede deshacer.** Además de retirar (`POST …/{id}/retirement`) hay devolver a la bolsa (`POST …/{id}/restoration`, auditado como `STANDARD_QUESTION_RESTORED`): un operador que se equivoca no tiene otra salida, porque nunca se borra.
- **La bandera también controla a los operadores.** Sin ella, los operadores ven la bolsa (`GET /api/v1/admin/standard-questions` responde `configurable: false`) pero escribir es `404`. Leer la bolsa del reclutador no depende de la bandera; copiar sí, porque es guardar el conjunto.
- **Pantallas.** En `/app/jobs/{id}/manage`, «Añadir de la bolsa» ofrece las activas agrupadas por categoría (`POST /app/jobs/{id}/questions/standard`, con si es obligatoria y el parámetro del campo); cada copia se marca «de la bolsa». `/app/operator/standard-questions` (enlazada desde el inicio del operador) añade, corrige, retira y devuelve, con formularios clásicos y redirección; en su formulario, elegir un dato del perfil ignora el selector de tipo (BR-APPQ-14).
- **Exportación de datos.** `standard_questions` queda excluida: es contenido de la plataforma, y quién la cambió está en la auditoría.

**Sub-paso 3, construido (08-dic-2026).** Desvíos y precisiones respecto a lo de arriba:

- **Una guardada es la pregunta completa.** Lleva si es obligatoria y el parámetro del campo, y se copia tal como se guardó; solo la estándar pide esos dos datos al copiarla. No guarda origen: guardar una copia de la bolsa estándar crea una pregunta nueva.
- **Quitar una guardada la borra.** No hay `active` como en la estándar: son datos del reclutador o de su empresa, y las copias no dependen de ellas.
- **Las copias que la vacante ya tenía se aceptan siempre.** `QuestionOrigins` compara con las preguntas guardadas en la vacante: una copia que ya estaba se conserva aunque su pregunta se haya retirado, borrado o ya no sea visible (por ejemplo, tras dejar la empresa). Solo una copia **nueva** tiene que venir de una estándar que exista o de una guardada de la bolsa visible; si no, `400 UNKNOWN`.
- **El máximo por bolsa** (`jobseeker.job.questions.saved-limit`, 200) se comprueba en la misma sentencia que inserta. Dos guardados a la vez pueden pasarlo por uno: es una defensa contra el abuso, no una regla de negocio. Mover a la empresa no lo aplica; una bolsa que lo supera solo deja de admitir nuevas.
- **Los eventos.** `auth` publica `company.member_joined` al aprobar una pertenencia, en la misma transacción. En `job`, el consumidor `job-saved-questions` llama a `movesavedquestionstocompany` y, con `account.anonymized`, a `erasepersonalsavedquestions` (caso de uso nuevo, no nombrado arriba). Los dos son idempotentes.
- **Exportación de datos.** La sección `savedQuestions` lleva lo que guardó la cuenta, personal o de empresa, sin el identificador de la empresa.
- **API.** `PUT`/`DELETE` llevan la versión vista (`DELETE …/{id}?version=`); las de otra bolsa son `404`.
- **Pantalla.** En `/app/jobs/{id}/manage`, cada pregunta tiene «Guardar en la bolsa» (`POST /app/jobs/{id}/questions/{posición}/saved`, no cambia la vacante). «Añadir de una bolsa» ofrece primero las guardadas y después la estándar, en un solo selector (`choice` con `saved:` o `standard:`). Una lista plegable muestra las guardadas con «Quitar de la bolsa» (`DELETE /app/jobs/{id}/saved-questions/{id}`). Corregir una guardada solo se puede por la API.

**Sub-paso 4, construido (08-dic-2026).** La parte de `job`:

- **Prellenado.** `AnswerPrefiller` sigue la tabla de arriba. `CandidateFacts` ganó las habilidades declaradas, con la clave de `SkillNames`. Una habilidad no declarada **no** se prellena con «no», porque no declararla no dice que no se tenga: se pregunta. La autorización de trabajo sí da «no», como la regla de elegibilidad. Los años salen con un decimal.
- **Opciones de una vinculada.** `ProfileField.catalog()` da los mismos códigos que guarda el perfil. Los países son los ISO 3166 de la JVM.
- **La huella** (`FormFingerprint`) es un SHA-256 del tipo, el texto, si es obligatoria, las opciones, el campo y su parámetro de cada pregunta, en orden. No incluye el origen ni los identificadores: guardar el mismo conjunto otra vez no invalida un formulario abierto.
- **`prefillapplicationform`** responde `404` si la vacante no es visible para candidatos o una regla se la oculta a este candidato. La bandera se mira en el dueño. El resto (envío, pantallas, anonimización) está en `tdd/ats-tracker-modules.md` §10.6.

**Sub-paso 5, construido (08-dic-2026).** Desvíos y precisiones respecto a lo de arriba:

- **Los nombres.** En `job`, el puerto es `QuestionFieldSuggestionPort` (en `suggestquestionlink`); en `matching`, el caso de uso es `suggestprofilefields` y el adaptador que implementa el puerto está en `infrastructure/adapter/in/questionlink`, registrado por exploración como el de la búsqueda (ARCH-04). Sin `matching`, `job` usa un puerto que nunca sugiere.
- **Las descripciones** están en `matching-module/src/main/resources/question-link/profile-fields.tsv`: tres por campo, dos en español y una en inglés; cuenta la más parecida. Una prueba exige que describan exactamente los campos de `ProfileField`. Sus vectores se calculan la primera vez que alguien pide una sugerencia y quedan en memoria por modelo. La pregunta va con la instrucción de consulta del modelo; las descripciones, sin ella.
- **La pregunta sí pasa por la redacción.** `EmbeddableText` es la única entrada al modelo (ADR-0017), así que también la redacta. Es inocuo para un texto del reclutador.
- **Límites propios** en `jobseeker.matching.question-link`: 3 s por llamada al modelo (un reclutador esperando, no la búsqueda), hasta 3 sugerencias, umbral 0,45, 2 llamadas a la vez y 30 s de espera tras una caída. El umbral y las descripciones son provisionales: **TD-064**.
- **La API** responde `available: false` sin el modelo y una lista vacía si nada pasa el umbral. Un campo que `job` no conoce se ignora. Pide la bandera `application-questions` como el resto de la configuración y valida el texto con las mismas reglas que una pregunta.
- **Pantalla.** Cada pregunta sin vínculo de una vacante que se puede editar tiene «Sugerir vínculo» (`POST /app/jobs/{id}/questions/{posición}/link-suggestions`, no cambia la vacante). La pantalla se repinta con las sugerencias debajo de esa pregunta; cada una tiene «Vincular a …» y, si el campo lo necesita, una caja para la habilidad, el idioma o el país. Aceptar (`PUT …/{posición}/link`) reemplaza el conjunto con la versión vista: la pregunta conserva su texto, si es obligatoria y su origen, toma el tipo del campo y queda `AI_SUGGESTED_ACCEPTED`. Una pregunta ya vinculada es `409`.

**Sub-paso 6, construido (09-dic-2026).** Desvíos y precisiones respecto a lo de arriba:

- **Dos fases, no un campo con el archivo dentro.** El archivo se sube primero (`ats`, `POST /api/v1/ats/answer-files`) y la respuesta lleva su identificador. Así el envío sigue siendo JSON y una transacción corta, el antivirus no corre dentro de ella (ADR-0021 §2) y reintentar un envío no vuelve a subir nada. Diseño y tabla: `tdd/ats-tracker-modules.md` §10.6 y `data-model.md` §4.17.1.
- **El propósito es `ANSWER`**, el que ya traía ADR-0021 (no `APPLICATION_ATTACHMENT`, como se escribió antes de leerlo). Mismos límites: PDF, DOCX sin macros, PNG o JPEG hasta 5 MB.
- **`job` solo conoce el tipo.** Una pregunta `FILE_UPLOAD` no tiene opciones, no se vincula a un campo del perfil, no se prellena ni se sugiere vínculo. Las tres tablas (`application_questions`, `standard_questions`, `saved_questions`) aceptan el tipo; la bolsa estándar no incluye ninguna de archivo, pero un operador puede añadirla.
- **Quién usa qué.** Solo el dueño usa su archivo y una sola vez; un identificador ajeno, ya usado o inventado es `INVALID_VALUE` en esa posición. Se comprueba al validar y se impone con la sentencia condicional al vincular.
- **Higiene.** Un archivo sin usar caduca a las 24 h (tarea cada 6 h, `jobseeker.ats.files.*`); la misma tarea borra objetos del almacén sin fila y se detiene sin borrar si encuentra más de lo esperado. Tope de 20 sin usar por cuenta (`LIMIT_REACHED`, `422 FILE_REJECTED`).
- **Anonimización (BR-DATA-05).** Al anonimizar (`profile.anonymized`) se marcan todos los archivos de la cuenta, se pide borrar los objetos por la bandeja y el reclutador ve «archivo eliminado por el titular»; la respuesta conserva el identificador.
- **Pantallas.** Aplicar, aceptar una invitación y responder un follow-up llevan el campo de archivo (`hx-encoding="multipart/form-data"`); el recruiter puede pedir un archivo en un follow-up (tipo «Archivo»). Ambos detalles enlazan la descarga (`/app/applications/{id}/answer-files/{file}/download`). Sin revisar en un navegador real (la revisión visual queda para el final).
- **Pendiente.** Un archivo de respuesta no se escanea otra vez al descargar; la firma de 5 minutos y `no-store` son lo único que lo protege, como el CV.

## 11. Decisiones abiertas

| ID | Pregunta | Recomendación |
|---|---|---|
| **D1** | ✅ **Resuelta (24-nov-2026).** ¿Quién puede publicar con capacidad de reclutador **no verificada**? | Se crea y edita sin verificación y se publica con un tope según la confianza en la cuenta (BR-JOB-22, §10.2). La verificación es un atributo de la cuenta (BR-ACCT-10) y vive en `auth` |
| **D2** | ¿Qué pasa con las vacantes publicadas de un reclutador que desactiva su capacidad? Sigue abierto en `domain-model.md` §8 | Mantenerlas bajo su gestión hasta que las transicione él; revisar al diseñar la desactivación de capacidades en `auth` |
| **D3** | ¿Una invitación vence o es permanente mientras la vacante esté abierta? | Permanente mientras la vacante lo esté (BR-ELIG-13 ya cubre la revocación manual) |
| **D4** | ¿Se unifican en un solo proceso periódico el archivado y las transiciones programadas? | Un caso de uso por preocupación, **un mismo planificador** que los dispara: no se duplica infraestructura y no se acopla la lógica |
| **D5** | `archivalDelayDays`: ¿archivo de configuración o tabla editable? | Configuración (`jobseeker.job.archival-delay-days`): cambiarla es un despliegue y evita una tabla de propósito general |

## 12. No cubierto todavía

- La normalización de requisitos contra la taxonomía (ADR-0019), que llega con su sub-paso en `cv`.
- Notificaciones al candidato cuando una vacante que siguió cambia de estado: ninguna regla la pide.

### 10.10 Archivado automático (construido el 10-dic-2026, cierra un hueco de la Ola 1)

La revisión del 10-dic-2026 encontró que `CLOSED → ARCHIVED` solo lo puede hacer el sistema (BR-JOB-14) y ese proceso no existía: una vacante publicada y cerrada no se podía eliminar nunca (BR-JOB-09 exige `ARCHIVED`) y seguía visible a los candidatos para siempre (BR-JOB-11). El criterio de salida de la Ola 1 («eliminarse manualmente») no se cumplía.

- **Caso de uso** `archiveexpiredclosedjobpostings`: archiva hasta una tanda de las `CLOSED` cerradas hace `archivalDelayDays` o más, las más viejas primero. Cada una se escribe con *compare-and-set* sobre su versión: si su dueño la reabrió entre leer y escribir se omite y no se fuerza (BR-JOB-07). Es idempotente y emite `job.posting_archived` por la bandeja, que `matching` ya consume.
- **Plazo y tanda por configuración** (decisión D5): `jobseeker.job.lifecycle.archival-delay-days` (3 a 5, 4 por omisión, se rechaza fuera de rango al arrancar) y `archival-batch-size` (200).
- **Disparo:** `ArchiveClosedJobPostingsJob`, cada hora (`archival-interval`) tras 5 minutos (`archival-initial-delay`). El planificador arrienda cada trabajo (TD-072), así que dos instancias no lo repiten.
- **Índice:** `idx_jp_closed` (parcial sobre `CLOSED`) ya existía y sirve el barrido.
- **No incluye** las transiciones programadas por el reclutador (BR-JOB-12 a 20), que siguen en la Ola 3 (`executescheduledjobpostingtransitions` sigue vacío).

### 10.11 Transiciones programadas (Ola 3, 11-dic-2026; BR-JOB-12 a 20 y BR-JOB-29)

El reclutador programa que una vacante cambie de estado en una fecha futura, y puede encadenar varias por adelantado (por ejemplo publicar el 15 de agosto y cerrar el 15 de septiembre). Es la mitad del bloque «Automatización del ciclo de vida» que faltaba: el archivado automático ya existe (§10.10).

**Catálogo programable (BR-JOB-12, 14).** Cuatro pares: `DRAFT → PUBLISHED`, `PUBLISHED → CLOSED`, `CLOSED → PUBLISHED` y `ARCHIVED → DELETED`. Nunca `ARCHIVED`, que solo lo hace el sistema (BR-JOB-14). El par se elige entero (`from` y `to`) porque `PUBLISHED` se alcanza desde dos orígenes.

**Reglas que valida el dominio al programar, en una función pura sobre las pendientes de la vacante** (el agregado dueño de la lista, BR-JOB-20):

| Regla | Qué rechaza |
|---|---|
| BR-JOB-12 | un par fuera del catálogo (`INVALID_PAIR`) |
| BR-JOB-19 | nada: programar no exige que la vacante esté ya en `from`; el estado solo importa al ejecutar |
| BR-JOB-15 | no rechaza: una pendiente hacia el mismo destino se **cancela y se reemplaza** |
| BR-JOB-20 | una fecha que rompe el orden de una cadena, es decir `to` de una igual a `from` de otra y la primera no es anterior (`CHAIN_ORDER`) |
| BR-JOB-29 (nueva) | una fecha pasada, o a menos de 60 segundos, o más allá del horizonte configurado (`SCHEDULE_PAST`, `SCHEDULE_TOO_FAR`) |

**Ejecución (`executescheduledjobpostingtransitions`).** Un proceso programado con candado (TD-072) cada minuto toma las pendientes cuya fecha ya pasó, con `FOR UPDATE SKIP LOCKED`, de la más antigua a la más reciente y en una tanda acotada. Para cada una, en este orden:

1. La vacante no existe o está eliminada → `SKIPPED` (`POSTING_GONE`).
2. La bandera `scheduled-transitions` no está encendida para su dueño → **se deja pendiente**, no se omite: reanuda al volver a encenderla.
3. Venció (pasó más de `max-lateness` desde su fecha, 24 horas por omisión) → `SKIPPED` (`EXPIRED`). Es **BR-JOB-29**: una publicación programada para el lunes a las 8 que se ejecutara el miércoles tras una caída sería peor que no ejecutarla. BR-JOB-16 no lo decía y se añade.
4. El estado actual ya no es `from` → `SKIPPED` (`STATE_CHANGED`), nunca se fuerza (BR-JOB-16).
5. Al publicar: si no cumple la puerta de publicar (suspendido, tope, REQ-R-10) o no tiene un requisito estructurado (BR-JOB-02) → `SKIPPED` (`PUBLISHING_DENIED` o `REQUIRED_TO_PUBLISH`).
6. Se ejecuta la transición con el iniciador **`SCHEDULED`**, con *compare-and-set* sobre la versión: si otra escritura se adelantó, se **deja pendiente** y se reintenta en la pasada siguiente (nunca se pierde ni se fuerza).
7. Se marca `EXECUTED`, se publica el mismo evento que la acción manual, se audita (`JOB_POSTING_STATUS_CHANGED` con `scheduled`) y las omitidas avisan al dueño.

`SCHEDULED` es un iniciador nuevo, distinto de `OWNER` y de `SYSTEM`: la tabla de la máquina de estados lo admite en los cuatro pares programables y nunca en `CLOSED → ARCHIVED`. Así la regla «archivar es del sistema» no se debilita.

**Cancelaciones.** El reclutador cancela una pendiente cuando quiera (BR-JOB-18). Ejecutar a mano una transición cancela la pendiente hacia ese mismo destino (BR-JOB-17), en la misma transacción.

**Aviso.** Solo cuando una se **omite**, porque es lo que el dueño no esperaba: `SCHEDULED_TRANSITION_SKIPPED`, categoría `ACCOUNT`, texto fijo sin el título de la vacante. Que una se ejecute queda en la auditoría y en el estado visible de la vacante.

**Zona horaria.** Se guarda en UTC. La pantalla interpreta la hora que escribe el reclutador en una zona configurable (`jobseeker.job.scheduling.zone`, `America/Guatemala` por omisión: UTC−6 todo el año), y la API recibe un instante con su desfase.

**Bandera.** `scheduled-transitions`, nacida `OFF` (ADR-0033). Apagada, programar, cancelar y listar responden `404` y nada se ejecuta.

**Rutas.** `GET`, `POST` y `DELETE /api/v1/job/postings/{id}/scheduled-transitions[/{scheduleId}]`, solo del dueño (una vacante ajena es `404`, BR-JOB-01), y una sección en la pantalla de gestión.

**Concurrencia al programar.** Un candado de transacción por vacante (`pg_advisory_xact_lock`) pone en fila dos programaciones simultáneas de la misma vacante, y el índice único parcial `(vacante, destino) WHERE PENDING` es la última defensa de BR-JOB-15.

**No incluye:** reprogramar editando una fila (se cancela y se vuelve a crear, o se programa de nuevo el mismo destino, que reemplaza), programar desde un borrador sin publicar por correo, ni calendarios recurrentes.

### 10.10 Vacantes ocultas por el descubrimiento (12-dic-2026, ADR-0035 §3 y §4)

Un candidato no ve las vacantes de su empleador actual, de las empresas que excluyó ni de los reclutadores que excluyó o lo excluyeron. `job` pide la lista a `cv` (`HiddenPostingsPort`) y la aplica **dentro** de las consultas (`HiddenSql`), para que ni la paginación ni el total delaten lo oculto: listado, búsqueda (también las alertas de búsquedas guardadas), detalle, puerta de postulación y formulario. Para quien está oculto, la vacante **no existe** (`404`), también con invitación directa, que salta reglas de elegibilidad y no la voluntad de las personas. `matching` usa la misma puerta para no dar puntaje. Las postulaciones ya enviadas no cambian (D56). Una invitación de recontacto pendiente queda en la bandeja y aceptarla responde `404`; impedir que se envíen nuevas es del paso de elegibilidad de contacto.
