# TDD — `ats-module` y `tracker-module`
## Sistema Inteligente de Análisis de Compatibilidad CV-Vacante con CRM de Postulaciones

| Campo | Valor |
|---|---|
| **Estado** | 🟡 En revisión |
| **Versión** | 0.7: diseño del formulario de postulación con respuestas (§10.6, 08-dic-2026). 0.6. Decisiones D1 a D6 cerradas por el responsable el 27-nov-2026; la Ola 1 completa, sub-pasos 0 a 6 (§10); solicitudes de información adicional construidas el 4-dic-2026 (§10.5) |
| **Fecha** | 26-nov-2026 |
| **Documentos relacionados** | ADR-0016 (bandeja de salida), ADR-0017 (F6, copia del perfil al postular), ADR-0021 (archivos), ADR-0027 (dueño de tablas), ADR-0031 (puntaje guardado), `domain-model.md` §3 a §6, `data-model.md` §4.8, §4.16 y §4.17, `03-lld.md` §4.1 y §7, `tdd/job-module.md` (§10.9), `tdd/cv-module.md` §7, `tdd/matching-module.md` §4, BR-TRACK-01 y 02, BR-APPQ-05 a 09 y 13, BR-CAND-01, BR-ACCT-05, BR-JOB-09 y 10, BR-VIS-01 a 03, BR-DATA-04 y 05, REQ-C-03, REQ-C-07, REQ-R-01 y 03, TD-010, TD-017, TD-040 |

---

## 1. Qué cubre este documento

El *Technical Design Document* de la postulación: `ats` (el pipeline del reclutador) y `tracker` (el seguimiento del candidato). Se escriben juntos porque comparten el agregado `Application` (`domain-model.md` §3) y porque decidir dónde vive cada pieza es la mitad del diseño.

| Ola | Qué entregan | Bloque de la hoja de ruta |
|---|---|---|
| **1** | El candidato postula (sin elegibilidad ni preguntas) y ve su estado; el reclutador ve el pipeline de su vacante ordenado y filtrable por puntaje, mueve candidatos de etapa, descarta o contrata, y descarga el CV recibido | «Postulación y pipeline mínimos» (3 sprints) |
| **2** | Elegibilidad al postular, invitación, preguntas de postulación con prellenado, solicitudes de información adicional, etapas configurables, notas internas | «ATS completo» y «Tracker completo» |

Este documento **nombra las carpetas de casos de uso** de los dos módulos, que hoy solo tienen esqueleto. Lo de la Ola 1 se puede implementar en cuanto exista la subida del CV (ADR-0021, aprobado el 26-nov-2026); lo de la Ola 2 queda esbozado y **se reconfirma al empezarla**.

**Precondición de la Ola 1:** el bloque «Almacenamiento de archivos» (ADR-0021). BR-CAND-01 exige un CV cargado para postular y `tdd/cv-module.md` (D1) decidió no relajarla, así que `submitapplication` no puede construirse antes que la subida del CV.

## 2. Reparto de responsabilidades

| Pieza | Dónde | Por qué allí |
|---|---|---|
| El agregado `Application`, su máquina de estados y **toda escritura** sobre postulaciones | `ats` | ADR-0027 ya asigna a `ats` las tablas `applications`, `application_answers` y las de seguimiento. Un solo escritor evita dos reglas de transición |
| Las vistas del candidato (mis postulaciones, el detalle con su historial) y sus pantallas | `tracker` | Es el contexto del candidato (`domain-model.md` §2). **No es dueño de tablas** (ADR-0027): lee por los casos de uso públicos de `ats`, nunca sus tablas |
| Postular y retirar una postulación | casos de uso de `ats`, llamados desde la API de `ats` | Son escrituras sobre el agregado. El candidato los usa, pero la regla vive con los datos |
| Quién es el dueño de la vacante y si acepta postulaciones | `job`, por un caso de uso interno nuevo (§5) | `ats` nunca lee `job_postings` |
| Si el candidato puede postular (nombre, contacto, CV) y sus datos para el reclutador | `cv`, por casos de uso internos nuevos (§5) | BR-CAND-01 es un dato de `cv`; la autorización del reclutador la hace `ats` antes de pedirlos |
| El puntaje en el pipeline y la copia del perfil al postular | `matching` (`snapshotapplicationprofile` ya existe; una lectura por lotes nueva, §5) | ADR-0031: los puntajes guardados son de `matching` |

**Desvío del modelo de dominio.** `domain-model.md` §6 dibuja a `tracker` con una **proyección** propia alimentada por `ApplicationStatusChangedEvent`. Para la Ola 1 se descarta: ADR-0027 dice que `tracker` no tiene tablas, y una proyección duplicaría el estado con su retraso. `tracker` consulta a `ats` en cada lectura (pocas filas por candidato). El evento sigue existiendo, para las notificaciones (ADR-0022).

## 3. Modelo de dominio

Un agregado, `Application`, en `ats.domain.model`. En la Ola 2 crece con `ApplicationAnswer` y `ApplicationFollowUpRequest` como entidades hijas (`domain-model.md` §3).

| Parte | Contenido | Invariantes principales |
|---|---|---|
| `Application` (raíz) | candidato (perfil y cuenta), vacante, CV con que postuló, `status`, `stage`, fechas, motivo de descarte, versión | Una sola **activa** por candidato y vacante (BR-TRACK-01); el candidato no es el dueño de la vacante (BR-ACCT-05); el CV pertenece al candidato |
| `ApplicationStatusChange` | de/a (`status`, `stage`), quién (candidato, reclutador o sistema), cuándo, motivo | Se registra **cada** cambio: es lo que hace visible el historial (BR-TRACK-02) y auditable el descarte (REQ-R-03) |

### 3.1 Estado y etapa

Dos ejes, como propone el LLD §4.1 (punto 4): un `status` grueso que dice si la postulación sigue viva, y una `stage` que dice dónde está dentro del pipeline.

| `status` | Significado | Terminal |
|---|---|---|
| `ACTIVE` | En proceso | No |
| `HIRED` | Contratado | Sí |
| `REJECTED` | Descartado por el reclutador | Para el candidato sí; el reclutador puede reabrirla (D3) |
| `WITHDRAWN` | Retirado por el candidato (REQ-C-03) | Sí |

En la Ola 1 las etapas son un **catálogo fijo**: `NEW → REVIEW → INTERVIEW → OFFER` (la plantilla por defecto de REQ-R-01). En la Ola 2 pasan a ser configurables por vacante (D2).

| Desde | Hacia | Quién | Regla |
|---|---|---|---|
| — | `ACTIVE` / `NEW` | candidato | Postular (§4.1) |
| `ACTIVE` (cualquier etapa) | `ACTIVE` (otra etapa) | reclutador dueño | Se puede avanzar o retroceder: un pipeline real vuelve atrás |
| `ACTIVE` | `REJECTED` | reclutador dueño | Con un motivo de un catálogo cerrado (REQ-R-03), nunca texto libre visible al candidato |
| `ACTIVE` | `HIRED` | reclutador dueño | Desde cualquier etapa |
| `ACTIVE` | `WITHDRAWN` | candidato dueño | REQ-C-03 |
| `REJECTED` | `ACTIVE` (la etapa que tenía) | reclutador dueño | **Reabrir** (D3, BR-TRACK-04): por ejemplo, el elegido no aceptó la oferta y se vuelve a quien ya pasó las pruebas, o a quien se descartó por no responder. Solo mientras la vacante no esté archivada ni eliminada |
| `HIRED`, `WITHDRAWN` | — | nadie | Terminales (D3) |

Como en `job`, la tabla de transiciones es **la única fuente** de qué puede pasar y se prueba exhaustivamente, cada par con cada iniciador. Toda transición es *compare-and-set* sobre la versión.

**Etapa pública y estado interno (D1, decidido por el responsable el 27-nov-2026; BR-TRACK-03).** La etapa tiene dos niveles:

- **Etapa pública**: las columnas del tablero kanban (`NEW`, `REVIEW`, `INTERVIEW`, `OFFER`). Es un catálogo **fijo, común a todos los reclutadores**, y es lo que el candidato ve en su tracker junto con el estado, con etiquetas en español (Recibida, En revisión, Entrevista, Oferta). Un final se muestra como Contratado, No continúa o Retirada.
- **Estado interno**: un estado propio del reclutador dentro de una columna (por ejemplo «Pendiente de aprobar sueldo» dentro de `OFFER`). Pertenece siempre a **exactamente una** columna, solo lo ve el reclutador y nunca sale en las respuestas ni en los eventos dirigidos al candidato. Moverlo dentro de la misma columna no es un cambio visible para el candidato (BR-TRACK-02 se refiere a la columna y al estado).

En la Ola 1 solo existe la etapa pública, con el catálogo fijo (D2, decidido). Los estados internos llegarían con las etapas configurables (REQ-R-01, `managepipelinestages`, Ola 2), previsiblemente como una tabla propia del reclutador y un `internal_stage_id` opcional en la postulación (expandir y contraer); su diseño se cierra con el análisis de esa ola (D2). Lo configurable son los estados internos; las columnas públicas siguen fijas, así el candidato ve siempre el mismo tablero sea cual sea el reclutador.

**Reabrir y repostular (D3, decidido por el responsable el 27-nov-2026; BR-TRACK-04 y BR-TRACK-05).** Un descarte es definitivo **para el candidato**, pero no para el reclutador. El reclutador dueño puede reabrir una postulación descartada, por el motivo que fuera (también la de quien dejó de responder), y vuelve a `ACTIVE` en la etapa que tenía, con su historial intacto: si había pasado las pruebas, sigue en `INTERVIEW` u `OFFER`. El candidato lo ve en su tracker como un cambio más (BR-TRACK-02). El candidato descartado **no puede volver a postular** a esa vacante, porque su proceso terminó; a esa vacante solo vuelve si el reclutador reabre su postulación. Sí puede postular, como cualquiera, a otras vacantes del mismo reclutador. Tras **retirarse** sí puede volver a postular, mientras la vacante acepte postulaciones (REQ-C-03), porque fue él quien lo dejó. Una contratación no se reabre. Lo impone un índice único parcial (§7).

## 4. Casos de uso

### 4.1 `ats`, Ola 1

Carpetas de `ats-module/src/main/java/com/usac/jobseeker/ats/application/usecase/`.

| Carpeta | Qué hace | Capacidad | Evento |
|---|---|---|---|
| `submitapplication` | El candidato postula. Comprueba que la vacante acepte postulaciones y no sea suya (`job`), que el candidato cumpla BR-CAND-01 (`cv`), y que no tenga ya una activa; crea la postulación en `ACTIVE`/`NEW` con el CV vigente; llama a `snapshotapplicationprofile` de `matching` en la misma transacción (TD-040). Idempotente con `Idempotency-Key` | candidato | `ApplicationSubmitted` |
| `withdrawapplication` | El candidato retira una postulación propia y activa | candidato, dueño | `ApplicationStatusChanged` |
| `changeapplicationstage` | El reclutador mueve una postulación activa de etapa; llama a `snapshotapplicationprofile` con `STAGE_CHANGED` (TD-040) | reclutador, dueño de la vacante | `ApplicationStatusChanged` |
| `decideapplication` | El reclutador descarta (con motivo) o contrata | reclutador, dueño de la vacante | `ApplicationStatusChanged` |
| `reopenapplication` | El reclutador reabre una postulación descartada en la etapa que tenía (D3); queda en el historial con quién y cuándo | reclutador, dueño de la vacante | `ApplicationStatusChanged` |
| `listjobapplications` | El pipeline de una vacante propia: postulaciones con puntaje, ordenadas por puntaje (o fecha) y filtrables por estado, etapa y puntaje mínimo, paginadas | reclutador, dueño de la vacante | — |
| `getapplication` | El detalle para el reclutador: datos y contacto del candidato (al haber postulado deja de estar enmascarado, REQ-C-07), desglose del puntaje e historial | reclutador, dueño de la vacante | — |
| `getapplicationcv` | Autoriza y pide la URL firmada del CV **con que se postuló** (ADR-0021 §3) | reclutador, dueño de la vacante | — |
| `listcandidateapplications` | Las postulaciones de un candidato, con su historial; **interna**, para `tracker` | interna | — |

### 4.2 `tracker`, Ola 1

Carpetas de `tracker-module/src/main/java/com/usac/jobseeker/tracker/application/usecase/`.

| Carpeta | Qué hace | Capacidad |
|---|---|---|
| `listmyapplications` | Mis postulaciones: vacante (título y estado, también si se cerró o eliminó, BR-JOB-09), `status`, `stage`, fechas. Compone `listcandidateapplications` de `ats` con la lectura de vacantes de `job` | candidato |
| `getmyapplication` | El detalle de una propia con su historial completo (BR-TRACK-02); la de otro no existe (`404`) | candidato, dueño |

`tracker` no escribe nada: retirar una postulación es `withdrawapplication` de `ats`.

### 4.3 Ola 2 (se reconfirma al empezarla)

| Módulo | Carpeta | Qué hace |
|---|---|---|
| `ats` | `submitapplication` (amplía) | Evalúa la elegibilidad con `validatejobeligibility` de `job` (respeta la invitación; ✅ construido, `tdd/job-module.md` §10.6) y guarda las respuestas confirmadas con la pregunta tal como se hizo (BR-APPQ-05 a 07 y 13; diseño en §10.6) |
| `ats` | `requestfollowup`, `answerfollowup`, `listfollowups`, `erasefollowupanswers` | Solicitudes de información adicional (BR-FUP-01 a 05) ✅ construidas (§10.5); `listfollowups` las lee para las dos partes y `erasefollowupanswers` vacía las respuestas al anonimizar |
| `ats` | `managepipelinestages` | Estados internos del reclutador (REQ-R-01), cada uno dentro de una columna pública fija; solo visibles para él (D1, BR-TRACK-03) |
| `ats` | `addapplicationnote` | Notas internas (REQ-R-02) |
| `tracker` | — (pantalla) | El formulario con las preguntas prellenadas desde el perfil, para confirmar (BR-APPQ-05/06). No es un caso de uso propio: lo arma `prefillapplicationform` de `job` (§10.6) |

## 5. Lo que este diseño pide a otros módulos

Casos de uso **internos** nuevos que `ats` y `tracker` consumen. Se nombran aquí porque `ats` es quien los necesita (`tdd/matching-module.md` §4 lo prevé así) y se crean con el sub-paso que los usa, en el módulo dueño del dato. Cada TDD dueño los anota en su lista.

| Módulo | Carpeta | Qué responde | Por qué no basta lo existente |
|---|---|---|---|
| `job` | `getapplicationgate` (existe) | Para (cuenta, vacante): `OPEN`, `NOT_FOUND` (no existe o no es visible para candidatos), `NOT_ACCEPTING` (cerrada o con `acceptingApplications = false`, BR-JOB-10) u `OWN_JOB` (BR-ACCT-05) | `getjobposting` devuelve al candidato un contrato sin dueño ni pausa; `getownedjobstate` solo responde al dueño |
| `job` | `getownedjobstate` (existe) | Si una vacante es del reclutador | Se reutiliza para autorizar el pipeline |
| `job` | `getpostingsummaries` (existe) | Por lotes, el título y el estado de unas vacantes, **también las eliminadas** (BR-JOB-09), para el tracker del candidato. Nombrado el 28-nov-2026 al construir el sub-paso 3: la primera redacción decía «la lectura de vacantes de `job`» sin nombrarla | `getjobposting` y el almacén excluyen las eliminadas, y el candidato debe seguir viendo su postulación, marcada (regla 9) |
| `cv` | `checkapplicationreadiness` (existe) | Qué le falta a la cuenta para postular según BR-CAND-01 (nombre, contacto, CV), el perfil de candidato y el identificador del CV vigente | El perfil de candidato no sabe si hay CV; la regla vive con el dato |
| `cv` | `getapplicantprofiles` (existe) | Por lotes: nombre, titular y contacto de los postulantes. Solo lo llama `ats` **después** de autorizar al reclutador | `getprofilesnapshot` excluye nombre y contacto a propósito (minimización); el reclutador de una postulación sí debe verlos (REQ-C-07) |
| `cv` | `presigncvdownload` (existe) | La URL firmada de una versión concreta del CV (ADR-0021 §3), sin autorizar: autoriza quien la pide | La autorización depende de la postulación, que `cv` no conoce (ARCH-06) |
| `matching` | `snapshotapplicationprofile` (existe) | Copia del perfil y foto del puntaje al postular y al cambiar de etapa. Su comando lleva la vacante como `UUID` y un motivo propio (`APPLIED`, `STAGE_CHANGED`): antes exponía tipos del dominio de `matching` y ARCH-04 impedía a `ats` construirlos | Cierra TD-040 |
| `matching` | `getapplicantscores` (existe) | Por lotes, para una vacante y un conjunto de perfiles: el puntaje vigente con su desglose y el de la postulación | Hoy no hay lectura pública de puntajes guardados para el reclutador |
| `auth` | `resolveactor` (existe) | La capacidad del actor; una cuenta en periodo de gracia ya se rechaza (`PENDING_DELETION`), lo que cumple BR-DATA-04 («no puede postular») | — |

## 6. Reglas de diseño que cruzan casos de uso

1. **La autorización sale del token y de la vacante raíz.** Toda acción del reclutador se autoriza por el `job_posting_id` de la postulación con `getownedjobstate` (LLD §6). Una postulación de una vacante ajena **no existe**: `404`, no `403`, igual que en `job` (§5, regla 2).
2. **Una postulación es de un candidato y la ve su dueño o el dueño de la vacante.** Nadie más, ni otro reclutador (BR-VIS-03) ni otro candidato.
3. **Postular es una transacción con orden fijo:** validar (vacante, preparación, duplicado) → insertar postulación e historial → copia en `matching` → evento a la bandeja. Si falla la copia, falla la postulación: nunca hay una postulación sin la foto de lo que se presentó (ADR-0017 F6, TD-040).
4. **BR-TRACK-01 lo impone la base**, no una lectura previa: el índice único parcial convierte la carrera de dos envíos en `409 ALREADY_APPLIED`. La lectura previa solo da un mensaje mejor en el caso común.
5. **Idempotencia** (`Idempotency-Key`, ADR-0016 y LLD §7): repetir el envío devuelve la misma postulación. Es el primer endpoint que la usa y paga la parte de escritor de TD-010.
6. **El puntaje se ordena en memoria, con tope.** Los puntajes viven en `matching` y `ats` no lee sus tablas. El pipeline lee todos los identificadores de la vacante, pide sus puntajes por lote y ordena; con el tope de 1 000 postulaciones activas por consulta el costo es de milisegundos (NFR-PERF-02: 200 en ≤ 3 s). Por encima haría falta una proyección (D4).
7. **Sin PII en `ats`.** Las tablas de la Ola 1 solo guardan identificadores, estados, fechas y un motivo codificado. Nombre y contacto se piden a `cv` al mostrar. Por eso la anonimización (BR-DATA-05) no toca `ats`: la postulación se conserva y `cv` devuelve el marcador «Candidato eliminado».
8. **Eventos solo con identificadores** (ADR-0016, BR-DATA-01): `ats.application_submitted` y `ats.application_status_changed`, con tipo de agregado `APPLICATION`.
9. **La vacante eliminada no borra nada** (BR-JOB-09): el pipeline deja de existir para el reclutador (la vacante es `404`), pero el candidato sigue viendo su postulación en el tracker, marcada.

## 7. Datos

Tablas de `ats` (ADR-0027). Las claves foráneas apuntan «hacia la izquierda» de la cadena `auth → cv → job → matching → ats`, como permite el ADR-0027:

```sql
-- Resumen; la migración real es V20261127130000__ats_create_applications.sql (sub-paso 1), con sus CHECK
-- completos y la clave foránea de cv_file_id hacia candidate_cv_files.
create table applications (
    id uuid primary key,
    candidate_profile_id uuid not null references candidate_profiles (id),
    candidate_account_id uuid not null references accounts (id),
    job_posting_id uuid not null references job_postings (id),
    cv_file_id uuid not null,               -- referencia a la versión del CV (ADR-0021 §5); su FK se define con la tabla de cv
    status varchar not null check (status in ('ACTIVE', 'HIRED', 'REJECTED', 'WITHDRAWN')),
    stage varchar not null check (stage in ('NEW', 'REVIEW', 'INTERVIEW', 'OFFER')),
    rejection_reason varchar check (rejection_reason in (...)),  -- catálogo cerrado, D5
    version bigint not null default 0,
    applied_at timestamptz not null,
    updated_at timestamptz not null,
    constraint ck_app_rejection check ((status = 'REJECTED') = (rejection_reason is not null))
);
-- BR-TRACK-01 y BR-TRACK-05: una sola postulación por candidato y vacante, salvo las retiradas
-- (REQ-C-03 deja repostular tras retirarse). Una descartada sigue contando: el candidato no puede
-- crear otra, y reabrirla reutiliza la misma fila (D3).
create unique index uq_app_one_per_job on applications (candidate_profile_id, job_posting_id)
    where status <> 'WITHDRAWN';
create index idx_app_job on applications (job_posting_id, status);
create index idx_app_candidate on applications (candidate_account_id, applied_at desc);

create table application_status_history (
    id uuid primary key,
    application_id uuid not null references applications (id),
    from_status varchar, to_status varchar not null,
    from_stage varchar, to_stage varchar not null,
    actor varchar not null check (actor in ('CANDIDATE', 'RECRUITER', 'SYSTEM')),
    rejection_reason varchar,
    changed_at timestamptz not null
);
```

Cambios al modelo que este diseño exige, a incorporar con el sub-paso que los use:

| # | Qué | Por qué |
|---|---|---|
| A1 | `applications` gana `candidate_account_id`, `cv_file_id`, `stage`, `version`, `updated_at` y `rejection_reason`; `status` gana su `CHECK` | `data-model.md` §4.8 solo tenía `status` sin valores; el índice único parcial ya estaba propuesto en el LLD §4.1 |
| A2 | `application_status_history`, nueva | Estaba en el ER sin diccionario (`03-lld.md` §4.3); BR-TRACK-02 y REQ-R-03 |
| A3 | El índice único es sobre `status <> 'WITHDRAWN'`, como ya proponía el LLD §4.1, y no solo sobre `status = 'ACTIVE'` | Tras D3, una descartada o contratada sigue contando: el índice impone a la vez BR-TRACK-01 y BR-TRACK-05, también ante dos envíos simultáneos, y reabrir reutiliza la misma fila. Corregido el 27-nov-2026: la primera redacción de esta fila decía lo contrario y contradecía el SQL de arriba |
| A4 | `candidate_account_id` además del perfil | El tracker y la autorización del candidato trabajan con la cuenta del token; sin ella habría que preguntar a `cv` el perfil en cada lectura |

## 8. API

Rutas de ejemplo; el contrato lo genera springdoc (ADR-0010) y hereda las convenciones y errores de `common`.

| Método y ruta | Caso de uso | Límite | Errores clave |
|---|---|---|---|
| `POST /api/v1/ats/jobs/{id}/applications` | `submitapplication` | escritura + `Idempotency-Key` | 404, 409 `ALREADY_APPLIED`, 409 `INVALID_STATE` (no acepta postulaciones), 403 `SELF_APPLICATION`, 422 `APPLICATION_REQUIREMENTS_MISSING` con lo que falta (BR-CAND-01) |
| `POST /api/v1/ats/applications/{id}/withdrawal` | `withdrawapplication` | escritura | 404, 409 `INVALID_TRANSITION` |
| `GET /api/v1/ats/jobs/{id}/applications?status&stage&minScore&sort&page&size` | `listjobapplications` | lectura | 404 (vacante ajena) |
| `GET /api/v1/ats/applications/{id}` | `getapplication` | lectura | 404 |
| `PUT /api/v1/ats/applications/{id}/stage` | `changeapplicationstage` | escritura | 404, 409 `INVALID_TRANSITION` / `STALE_STATE` |
| `POST /api/v1/ats/applications/{id}/decision` `{HIRED \| REJECTED, reason}` | `decideapplication` | escritura | 400 sin motivo al descartar, 409 |
| `POST /api/v1/ats/applications/{id}/reopening` `{version}` | `reopenapplication` | escritura | 404, 409 `INVALID_TRANSITION` (no está descartada) / `INVALID_STATE` (vacante archivada) / `STALE_STATE` |
| `GET /api/v1/ats/applications/{id}/cv` | `getapplicationcv` | lectura | `302` a la URL firmada; 404; 410 si el titular eliminó su cuenta |
| `GET /api/v1/tracker/applications?page&size` | `listmyapplications` | lectura | 400 `VALIDATION_FAILED` (`page` o `size` fuera de rango) |
| `GET /api/v1/tracker/applications/{id}` | `getmyapplication` | lectura | 404 |

**Desvío del LLD §7:** retirar es `POST …/withdrawal`, no `DELETE /applications/{id}`. Retirar no borra nada: la postulación se conserva y cambia de estado, y un `DELETE` lo diría al revés.

Las pantallas HTMX (`/app/applications/**` del candidato y `/app/jobs/{id}/pipeline` del reclutador) se construyen con el flujo completo de la Ola 1, no por endpoint.

## 9. Pruebas

- **Máquina de estados:** todos los pares (estado y etapa de origen, destino, iniciador); los válidos pasan y los demás fallan con `INVALID_TRANSITION`.
- **BR-TRACK-01 con Postgres real:** dos envíos simultáneos del mismo candidato tienen exactamente un ganador, repetido en varias rondas como la carrera de publicar en `job`; repostular tras retirarse funciona.
- **Idempotencia:** el mismo `Idempotency-Key` devuelve la misma postulación sin crear otra ni otra copia en `matching`.
- **Autorización:** cada caso de uso contra el candidato dueño, otro candidato, el reclutador dueño de la vacante, otro reclutador y una cuenta en periodo de gracia; lo ajeno es `404`.
- **Reglas de postular:** vacante en borrador, cerrada, pausada, eliminada y propia (BR-ACCT-05); candidato sin nombre, sin contacto o sin CV (BR-CAND-01).
- **TD-040:** postular y cambiar de etapa dejan la copia del perfil y la foto del puntaje; si la copia falla, no queda postulación.
- **Pipeline:** orden por puntaje con empates, filtros y paginación; un postulante sin vector todavía aparece como «puntaje pendiente», nunca con un número a medias.
- **Anonimización:** tras anonimizar al candidato la postulación sigue en el pipeline con el marcador y sin contacto, y su CV responde `410`.
- **Privacidad:** eventos y logs sin nombre, contacto ni nombre de archivo (BR-DATA-01).
- **Mutación (PIT):** sobre la máquina de estados, como en `job`.
- **TD-017:** `ats` y `tracker` suman controladores y contextos de prueba. Este bloque es el disparador de la deuda: las pruebas web nuevas reutilizan un contexto compartido en lugar de crear uno por clase.

## 10. Orden de entrega (Ola 1)

| Sub-paso | Entrega | Depende de |
|---|---|---|
| 0 | Subida y descarga del CV en `cv` (`checkapplicationreadiness` incluido). **Hecho:** la subida y la descarga llegaron con el bloque de archivos (ADR-0021); `checkapplicationreadiness` se construyó el 27-nov-2026 | ADR-0021 (aprobado) y sus verificaciones V1 a V3 |
| 1 | Migración de `applications` (A1, A3, A4) y `application_status_history` (A2); dominio con la máquina de estados y su prueba exhaustiva. **Hecho** el 27-nov-2026 | 0 |
| 2 | `getapplicationgate` en `job`; `submitapplication` con idempotencia, copia en `matching` (TD-040) y su evento; API. **Hecho** el 27-nov-2026 (§10.1) | 1 |
| 3 | `withdrawapplication`; `listcandidateapplications`; `tracker` con `listmyapplications` y `getmyapplication` **Hecho** el 28-nov-2026 (§10.2) | 2 |
| 4 | `getapplicantscores` en `matching` y `getapplicantprofiles` en `cv`; `listjobapplications` y `getapplication` **Hecho** el 28-nov-2026 (§10.2) | 2 |
| 5 | `changeapplicationstage`, `decideapplication` y `reopenapplication`; `presigncvdownload` y `getapplicationcv`. **Hecho** el 28-nov-2026 (§10.3) | 4, 0 |
| 6 | Pantallas HTMX del candidato y del pipeline. **Hecho** el 28-nov-2026 (§10.3) | 3, 5 |

### 10.1 Lo construido en los sub-pasos 1 y 2 (27-nov-2026)

- **Datos:** `V20261127130000__ats_create_applications.sql` con las dos tablas de §7. `application_status_history` se añadió a la lista de tablas de `ats` del ADR-0027.
- **Dominio:** `Application` es inmutable y cada movimiento devuelve la postulación nueva con su fila de historial (`Transition`), así no se puede guardar un cambio sin su historial. La tabla de transiciones vive en `ApplicationMove` y la prueba recorre las 240 combinaciones (movimiento, estado, columna, iniciador), con exactamente 20 válidas.
- **Postular:** el orden de la regla 3 es capacidad → reserva de la clave → puerta de `job` → preparación de `cv` → duplicado → inserción → copia en `matching` → evento → respuesta guardada, en una sola transacción. La inserción es `INSERT … ON CONFLICT (candidate_profile_id, job_posting_id) WHERE status <> 'WITHDRAWN' DO NOTHING`: de dos envíos simultáneos uno solo escribe, probado en 10 rondas contra Postgres.
- **Idempotencia (paga TD-010):** la cabecera `Idempotency-Key` es **opcional**; sin ella, un duplicado es `409 ALREADY_APPLIED`. Con ella, repetir el envío devuelve `201` con la misma postulación, y la misma clave para otra vacante es `422 IDEMPOTENCY_KEY_REUSED`. El puerto vive en `common` y el adaptador en `app`, porque la tabla es de infraestructura; la reserva es un `INSERT … ON CONFLICT DO NOTHING` que hace esperar a un reintento simultáneo hasta que el primero confirme. Las claves se purgan cada hora con una retención de 24 h.
- **Errores nuevos** (sobre estándar): `403 SELF_APPLICATION`, `409 ALREADY_APPLIED`, `422 APPLICATION_REQUIREMENTS_MISSING` (con `FULL_NAME`, `CONTACT` o `CV` en `details`) y `422 IDEMPOTENCY_KEY_REUSED`.
- **Pendiente de este bloque:** la prueba «si la copia en `matching` falla, no queda postulación» se cubre en la unitaria (el caso de uso se detiene antes del evento y de la respuesta) y por la transacción de Spring; no hay una prueba de punta a punta que fuerce el fallo, porque `matching` solo falla si el perfil no existe, y eso ya lo rechaza antes `cv`.

### 10.2 Lo construido en los sub-pasos 3 y 4 (28-nov-2026)

- **Retirar** (`POST /api/v1/ats/applications/{id}/withdrawal`): compare-and-set sobre la versión leída, con su fila de historial y el evento `ats.application_status_changed`. La de otro candidato es `404`; una que ya terminó, `409 INVALID_TRANSITION`. Tras retirarse se puede volver a postular (REQ-C-03).
- **Lo que ve el candidato** se arma en `ats` (`CandidateApplication`) **sin el motivo de un descarte**, para que ningún consumidor pueda mostrárselo por olvido (BR-TRACK-03).
- **`tracker`** compone `listcandidateapplications` de `ats` con `getpostingsummaries` de `job` (dos lecturas por petición, sin tablas propias): `GET /api/v1/tracker/applications` y `GET /api/v1/tracker/applications/{id}`. La postulación a una vacante eliminada sigue apareciendo, con `job.status = DELETED` (BR-JOB-09).
- **El tracker pagina (TD-080, 10-dic-2026).** `GET /api/v1/tracker/applications` devuelve `{content, page, size, totalElements}` (`api-contract-overview.md` §8): `page` desde 0 (hasta 10 000) y `size` de 1 a 100, 20 por omisión; la pantalla `/app/applications?page=` ofrece «Más recientes» y «Más antiguas». `ats` lee con `limit`/`offset` y cuenta el total (tres consultas por petición: la página, su historial y el total). El detalle **no** busca dentro de la lista: `ats` lee por identificador y comprueba el dueño (la de otro candidato es `404`), así que una postulación antigua se encuentra caiga en la página que caiga. Un `page` torcido en la pantalla se corrige a la primera o última posible; en la API es un `400 VALIDATION_FAILED`.
- **El pipeline** (`GET /api/v1/ats/jobs/{id}/applications`) se autoriza con `getownedjobstate` y ordena en memoria (regla 6):
  - por puntaje, el mayor primero; a igual puntaje, quien postuló antes; los pendientes al final;
  - o por fecha, la más reciente primero;
  - filtra por estado, columna y puntaje mínimo (que deja fuera a los pendientes);
  - pagina con `page` y `size` (hasta 100);
  - pide a `cv` los datos solo de la página devuelta.
  
  Por encima de 1 000 postulaciones ordena solo las primeras y lo marca con `truncated: true`; es el disparador de la proyección de D4, registrado como TD-048.
- **El detalle** (`GET /api/v1/ats/applications/{id}`) da al dueño de la vacante el contacto (REQ-C-07), el puntaje con su desglose y el de postular, y el historial con los motivos. Se autoriza antes de pedir nada a `cv`. Tras anonimizar al candidato, la postulación sigue con el marcador «Candidato eliminado» y sin contacto (BR-DATA-05).
- **Hueco encontrado y corregido en `matching`** (TD-R57): el recálculo solo recorría los pares con puntaje guardado. Una postulación enviada antes de que existiera el vector del perfil o de la vacante habría quedado «pendiente» para siempre en el pipeline. Ahora el recálculo también recorre los pares postulados (`application_profile_snapshots`, con un índice nuevo por vacante) y los guarda con el motivo `APPLIED`.
- **El puntaje real, de punta a punta:** dos casos en `MatchingEmbeddingEndToEndIntegrationTest`, que tiene un Ollama simulado. Con los vectores ya calculados, el pipeline y el detalle muestran el puntaje, su desglose de seis dimensiones, el de postular y el motivo `APPLIED`. Si se postula antes de que existan, el pipeline dice `PENDING` y el puntaje aparece cuando el trabajador los calcula (TD-R57). Este segundo caso se validó quitando la corrección: la prueba falla con `PENDING` donde esperaba `OK`.

### 10.3 Lo construido en los sub-pasos 5 y 6 (28-nov-2026)

- **Movimientos del reclutador.** Cambiar de etapa, decidir y reabrir comparten un solo flujo (`RecruiterMoves`):
  1. la capacidad de reclutador;
  2. la postulación de una vacante propia, o `404`;
  3. el estado de la vacante, que debe permitir el movimiento;
  4. la versión que el reclutador leyó, que debe ser la guardada, o `409 STALE_STATE`;
  5. el movimiento del dominio;
  6. el compare-and-set con su historial, y el evento.

  La API pide la versión en el cuerpo, como la de `job`.
- **Cambiar de etapa** (`PUT …/stage`) pide además a `matching` la foto `STAGE_CHANGED`, en la misma transacción: **TD-040 queda cerrada**, probado de punta a punta con el Ollama simulado.
- **Decidir** (`POST …/decision`): descartar exige un motivo del catálogo de D5 y contratar lo prohíbe.
- **Reabrir** (`POST …/reopening`, la ruta que esta tabla no tenía) se rechaza con `409 INVALID_STATE` si la vacante está archivada; si está eliminada, la postulación ya no existe para el reclutador.
- **El CV** (`GET …/cv`): `ats` autoriza y `presigncvdownload` de `cv` firma la versión con que se postuló, también si después se subió otra. Si el titular eliminó su cuenta, la versión existe pero está borrada, y la respuesta es `410 RESOURCE_GONE` (error nuevo `GoneException` en `common`). Probado contra el almacén S3 real: los bytes descargados son los de la versión enviada.
- **Pantallas** (Thymeleaf + HTMX, con las mismas convenciones que las de `cv`: CSRF en la cabecera, CSP sin estilos ni scripts en línea, los conflictos como `422` que solo reemplazan la zona de errores):
  - candidato, en `tracker`: `/app/applications` (lista) y `/app/applications/{id}` (detalle con historial y el botón de retirar, que llama a `withdrawapplication` de `ats`). Las etiquetas están en español y nunca aparece el motivo de un descarte (BR-TRACK-03);
  - reclutador, en `ats`: `/app/jobs/{id}/pipeline` (el tablero, con las cuatro columnas públicas de D1 y aparte las terminadas, hasta 100 por puntaje con aviso si hay más) y `/app/pipeline/applications/{id}` (contacto, desglose del puntaje, historial con motivos, formularios para mover, descartar, contratar y reabrir, y el enlace al CV).
- **Cómo se llega a ellas (TD-050, resuelta el 28-nov-2026).** Las pantallas de vacantes de `job` (`tdd/job-module.md` §10.3) llevan a estas: el candidato postula desde el detalle de una vacante (el envío lo atiende `tracker` con `submitapplication`) y el reclutador llega al tablero desde «Mis vacantes».

### 10.4 El pipeline que recibe un respaldo (29-nov-2026, ADR-0024)

La autorización sigue siendo por dueño de la vacante, así que un traspaso mueve el acceso sin tocar `ats`. Una regla nueva: **un reclutador nunca ve en un pipeline su propia postulación** (BR-ACCT-05), tampoco en el listado, el detalle, el CV ni los movimientos, porque un respaldo puede haber postulado a una vacante que luego recibe.

### 10.5 Solicitudes de información adicional (4-dic-2026, TD-061)

- **Dominio:** `FollowUpRequest` (agregado, `PENDING → ANSWERED`, una sola vez) con sus `FollowUpItem` (pregunta y respuesta en la misma fila, `data-model.md` §4.17). De 1 a 10 preguntas; las de opción llevan de 2 a 10 opciones distintas. Las respuestas se normalizan por tipo (`true`/`false`, número sin ceros de más, las opciones en el orden en que se ofrecieron) y una obligatoria no puede quedar vacía.
- **Tipos:** todos los de BR-APPQ-01. La carga de archivo (`FILE_UPLOAD`) llegó con el sub-paso 6 de `tdd/job-module.md` §10.9 (§10.6): su respuesta es el identificador de un archivo subido antes.
- **Quién:** pide el dueño de la vacante de una postulación **en curso** (BR-FUP-03); terminada, `409 INVALID_STATE`. A lo sumo **3 pendientes a la vez** por postulación (`400`, `pending: TOO_MANY`): más sería usar la solicitud como un formulario nuevo. Responde solo el candidato; leen los dos; para cualquier otro no existe (`404`).
- **Nunca mueve la postulación** (BR-FUP-05): ni la versión, ni el estado, ni la elegibilidad; tampoco emite `ApplicationStatusChanged`. La prueba de integración lo comprueba con la versión de la fila.
- **Avisos:** `FOLLOW_UP_REQUEST` al candidato y `FOLLOW_UP_ANSWERED` al reclutador, de la categoría `APPLICATIONS` y por tanto también por correo (ADR-0022). Se emiten en la misma transacción con `NotifyAccountUseCase`, como el resto de avisos directos de `ats`. La auditoría guarda solo cuántas preguntas (el texto puede tener datos, BR-DATA-01).
- **Datos personales:** la exportación incluye `followUps` (pregunta y respuesta, sin quién la pidió); al anonimizar, el consumidor de `profile.anonymized` vacía `answer_value` y conserva preguntas, estado y fechas (BR-DATA-05).
- **API:** `POST`/`GET /api/v1/ats/applications/{id}/follow-ups`, `POST /api/v1/ats/follow-ups/{id}/answers` (`204`). **Pantallas:** una sección del detalle de la postulación para cada parte (`/app/pipeline/applications/{id}/follow-ups` en `ats`, `/app/applications/{id}/follow-ups` en `tracker`), cargada con `hx-get` y con su propio controlador para que sus errores no usen los textos del pipeline. El formulario del reclutador ofrece tres preguntas; la API admite diez.

### 10.6 Formulario de postulación y respuestas (construido el 08-dic-2026, Ola 2)

**Construido el 08-dic-2026** (sub-paso 4 de `tdd/job-module.md` §10.9); los desvíos están al final de esta sección. Es la mitad de BR-APPQ-05 a 09 y 13 que toca a `ats` y `tracker`. Las preguntas, sus bolsas y el prellenado son de `job`, en `tdd/job-module.md` §10.9.

- **El formulario.** `tracker` lo arma con `prefillapplicationform` de `job` (`getapplicationform` no hace falta como caso de uso propio: `tracker` solo pinta), que devuelve las preguntas en orden, el valor prellenado de cada una y la huella del formulario.
  - Cada respuesta prellenada lleva su casilla «Confirmo» (BR-APPQ-06). Editarla la convierte en escrita por el candidato.
  - Una vacante sin preguntas sigue postulándose con un clic, como hoy.
- **El envío** (`submitapplication`, ampliado). La petición lleva, además de la clave de idempotencia, la huella y una respuesta por pregunta (`questionId`, valor, `confirmed`). El orden de las comprobaciones:
  1. Vacante y elegibilidad, como hoy (`404`/`422 NOT_ELIGIBLE`), y preparación del candidato (BR-CAND-01).
  2. **Huella.** Si no coincide con la actual, `409 STALE_STATE`: el formulario cambió y se vuelve a cargar, sin guardar nada (BR-APPQ-13).
  3. **Respuestas.** Se valida cada una contra el tipo de su pregunta, con el mismo normalizador que los follow-ups (§10.5). Una obligatoria vacía o una prellenada sin `confirmed` es `400 VALIDATION_FAILED`, con la posición de cada una en `details` (BR-APPQ-02, BR-APPQ-06).
- **El origen lo decide el servidor, no el cliente.** `ats` vuelve a pedir el prellenado. Si la respuesta coincide con el valor prellenado, es `AUTO_FILLED_FROM_PROFILE`; si no, `CANDIDATE_PROVIDED` (BR-APPQ-05, BR-APPQ-07 y BR-APPQ-09). Así un cliente no puede marcar como «del perfil» un dato que escribió.
- **Las respuestas guardan la pregunta tal como se hizo** (BR-APPQ-13). `application_answers` copia el texto, el tipo, las opciones, el campo vinculado y la posición. `application_question_id` queda como referencia sin clave foránea, porque ADR-0027 no cruza claves entre contextos y la pregunta puede cambiar o borrarse después.
  - Se guardan en la misma transacción que la postulación y bajo la misma clave de idempotencia: repetir el envío no duplica respuestas.
- **Nunca deciden nada** (BR-APPQ-08). No cambian el estado, la etapa ni el puntaje, y no se emite ningún evento por ellas: `ApplicationSubmitted` no cambia de forma.
- **El pipeline** (BR-APPQ-09). `getapplication` añade las respuestas con su origen, y el detalle `/app/pipeline/applications/{id}` las muestra con la etiqueta «Del perfil» o «Escrita por el candidato». El candidato las ve en el detalle de su postulación en `tracker`.
- **Datos personales.** La exportación incluye `answers` (pregunta y respuesta). Al anonimizar, el consumidor de `profile.anonymized` vacía `answer_value` y conserva la pregunta, el origen y las fechas (BR-DATA-05), igual que los follow-ups.
- **Carga de archivo (construida 09-dic-2026, sub-paso 6).** Dos fases: `POST /api/v1/ats/answer-files` (multipart `file`) valida por contenido, escanea y guarda con el propósito `ANSWER` del almacén de ADR-0021, y devuelve un `id` que es el **único valor** de la respuesta (en el formulario de postular, al aceptar una invitación y en un follow-up). Al enviar, en la misma transacción, `ats` comprueba que el archivo es del candidato y está sin usar y lo vincula con una sentencia condicional; si dos envíos compiten, uno falla entero. La API nunca expone la clave del objeto. La descarga (`GET …/applications/{id}/answer-files/{file}/download`, y su ruta de pantalla) responde `302` a una URL firmada de 5 minutos con `no-store`, solo al candidato de la postulación o a quien gestiona su vacante (esto último queda en la auditoría como `APPLICANT_FILE_ACCESSED`); para otros es `404`, y `410` si el titular fue anonimizado. Las pantallas envían el archivo con el formulario (`multipart`) y `tracker` lo sube por el mismo caso de uso que la API.

**Lo construido y sus desvíos (08-dic-2026).**

- **Las respuestas van por posición, no por `questionId`.** `job` regenera los identificadores de las preguntas cada vez que reemplaza el conjunto, así que no identifican una pregunta entre ediciones. La huella ya garantiza que el formulario es el mismo, y la posición basta. `application_answers` no tiene `application_question_id`: es única por `(application_id, position)`.
- **Se guarda una fila por pregunta**, también las opcionales sin responder (`answer_value` nulo), para que el reclutador vea qué se preguntó.
- **Confirmar.** Solo una respuesta **igual** a la prellenada necesita «Confirmo» (`400 NOT_CONFIRMED`). Si el candidato la cambia, es suya y no hace falta. `confirmed_by_candidate` es `true` en todas las filas guardadas: lo escrito se confirma al enviarlo.
- **El normalizador** se extrajo de los follow-ups a `AnswerValues`, en el dominio de `ats`. El tipo de pregunta de `ats` pasó a llamarse `QuestionType` porque ya no es solo de los follow-ups. La validación de las **preguntas** sigue siendo propia de cada módulo: comparten los límites, no el código.
- **Sin preguntas o sin la bandera.** El formulario mira la bandera `application-questions` en el **dueño** de la vacante. Sin ella, o sin preguntas, se postula con un clic, sin cuerpo. Si la vacante tiene formulario y el envío no trae la huella, es `409 STALE_STATE`.
- **El formulario oculta lo que el candidato no ve.** `prefillapplicationform` responde `404` si la vacante no es visible para candidatos o una regla se la oculta (BR-ELIG-04).
- **API.** `GET /api/v1/ats/jobs/{id}/application-form` devuelve el formulario. El envío acepta un cuerpo opcional `{fingerprint, answers: [{position, values, confirmed}]}`. El detalle del reclutador (`GET /api/v1/ats/applications/{id}`) trae `answers`. El detalle del candidato en la API de `tracker` todavía no las trae: solo la pantalla.
- **Pantallas.**
  - La vacante (`/app/jobs/{id}`) carga el formulario de `tracker` (`GET /app/jobs/{id}/application-form`) en su zona de postular. Cada respuesta va en `a{posición}` y su «Confirmo» en `c{posición}`. Los errores salen por número de pregunta.
  - Aceptar una invitación a una vacante con preguntas lleva a `/app/invitations/{id}/acceptance-form`. Ese formulario envía a `POST /app/invitations/{id}/answers`, y `respondinvitation` pasa las respuestas al envío.
  - El detalle del reclutador muestra «Respuestas al postular» con «Del perfil» o «Escrita por el candidato». El del candidato muestra «Tus respuestas al postular».
- **Casos de uso nuevos.** `listmyapplicationanswers` (el candidato ve las suyas, solo si la postulación es suya) y `eraseapplicationanswers`. Este último lo llama el mismo consumidor `ats-follow-up-erasure` con `profile.anonymized`; los dos pasos son idempotentes.
- **Exportación.** La sección `answers` lleva la pregunta, la respuesta, el origen y la fecha.

### 10.7 El CV de marca de un postulante (construido el 11-dic-2026, Ola 3)

`ats` es quien sabe qué postulaciones puede ver cada reclutador, así que **autoriza** y `cv` **genera** (`tdd/cv-module.md` §10.11). `generatebrandedcv` aplica la misma regla que el CV con que postuló la persona (`getapplicationcv`): la postulación debe ser de una vacante que el reclutador gestiona —la suya o la de su empresa— y nunca la propia (BR-ACCT-05); si no, `404`. Después pide el PDF a `cv` por el puerto `BrandedCvPort` (adaptador `out/cv`, único lugar que nombra tipos de `cv`), que comprueba que la plantilla sea del reclutador y registra la exportación. La auditoría `BRANDED_CV_EXPORTED` lleva la plantilla y si incluyó contacto, nunca el contenido. `includeContact` es falso por omisión en la API y en la pantalla (BR-CVGEN-04).

Rutas: `POST /api/v1/ats/applications/{id}/branded-cv` y `GET .../branded-cv/templates`; en la web, un fragmento en el detalle de la postulación (`/app/pipeline/applications/{id}/branded-cv`) que se pide al cargar: con la bandera `cv-generator` apagada responde `404` y el detalle no muestra nada. Ambas rutas comparten la política de límite `generate`.

## 11. Decisiones abiertas

| ID | Pregunta | Recomendación |
|---|---|---|
| **D1** | ¿El candidato ve la etapa interna (`INTERVIEW`, `OFFER`) o solo el `status`? | **Decidida el 27-nov-2026 por el responsable:** ve el estado y la etapa pública (las columnas del tablero kanban). Los estados internos que defina el reclutador dentro de una columna son solo suyos (§3.1, BR-TRACK-03) |
| **D2** | ¿Etapas fijas en la Ola 1 o configurables desde el principio? | **Decidida el 27-nov-2026 por el responsable:** fijas en la Ola 1 (`NEW → REVIEW → INTERVIEW → OFFER`, las columnas públicas de D1). La configuración de la Ola 2 (estados internos del reclutador, REQ-R-01) se decidirá con un análisis más profundo al empezar esa ola; lo escrito en §3.1 y §4.3 sobre ella es la dirección prevista, no un diseño cerrado |
| **D3** | ¿Un descarte o una contratación pueden reabrirse? ¿Puede repostular quien fue descartado? | **Decidida el 27-nov-2026 por el responsable:** el reclutador puede reabrir un descarte (por ejemplo, el elegido no aceptó y se vuelve a otro que ya pasó las pruebas, o a quien se descartó por no responder); vuelve a la etapa que tenía. El candidato descartado no puede repostular a esa vacante, solo vuelve si el reclutador lo reabre; sí puede postular a otras vacantes del mismo reclutador. Una contratación no se reabre (§3.1, BR-TRACK-04 y BR-TRACK-05) |
| **D4** | ¿Cuándo hace falta una proyección del puntaje en `ats` para ordenar el pipeline en SQL? | **Decidida el 27-nov-2026 por el responsable:** el pipeline ordena en memoria con el tope de §6 (regla 6), sin duplicar el puntaje en `ats`. La proyección solo se construye cuando una vacante supere ese tope o el pipeline medido pase de 1 s; ese disparador se registrará como deuda técnica al construir el pipeline (sub-paso 4) |
| **D5** | El catálogo de motivos de descarte (REQ-R-03 es de la Ola 2; se adelanta un catálogo mínimo porque un descarte sin motivo no se podría auditar después) | **Decidida el 27-nov-2026 por el responsable:** catálogo corto y cerrado (`NOT_A_FIT`, `POSITION_FILLED`, `CANDIDATE_UNRESPONSIVE`, `OTHER`), interno: el candidato ve «No continúa», sin el motivo (BR-TRACK-03). Al reabrir (D3) el motivo se quita de la postulación, pero queda en `application_status_history`, así que la auditoría no lo pierde. El catálogo completo de REQ-R-03 se revisa en la Ola 2 |
| **D6** | ¿El candidato recibe un aviso cuando cambia su estado? | **Decidida el 27-nov-2026 por el responsable:** sí, pero llega con las notificaciones (ADR-0022, sin escribir). En la Ola 1, BR-TRACK-02 se cumple al consultar el tracker. Los eventos `ApplicationStatusChanged` ya salen por la bandeja, así que las notificaciones los consumirán sin cambiar `ats`. Un cambio de estado interno (D1) no genera aviso |

## 12. No cubierto todavía

- Notificaciones por correo e in-app (ADR-0022).
- La generación del CV de marca desde el pipeline (Ola 3).
- Analítica del embudo (REQ-R-09).
- Organizaciones y equipos de reclutadores: hoy el dueño de la vacante es una cuenta (ADR-0024, sin escribir).

## 13. Candidatos guardados e historial de la empresa (ADR-0035 §5 y §8), 13-dic-2026

Los dos van detrás de `talent-discovery-identity` (apagada, `404`).

| Caso de uso | Qué hace | API y pantalla |
|---|---|---|
| `managesavedcandidates` | Guarda desde un sugerido mostrado o una postulación propia; lista nombre y titular; quita. Tope de 500; guardar es idempotente. Quien hoy está oculto no se lista ni se cuenta | `/api/v1/ats/saved-candidates`, `/app/saved-candidates` |
| `getcompanyhistory` | Postulaciones del candidato a vacantes de la empresa (o propias, si es independiente), con quién las llevó, cambios, motivo de descarte y notas. Se llega por un sugerido, un guardado o una postulación; cada lectura queda auditada (`COMPANY_HISTORY_VIEWED`) | `/api/v1/ats/company-history`, `/app/company-history` |
| `erasesavedcandidates` | Al anonimizar, borra lo que la cuenta guardó y lo que guardaron de ella | evento `profile.anonymized` |

Tabla `saved_candidates`: solo identificadores de las dos cuentas y la fecha. Las vacantes de la empresa salen de `job` (`getcompanypostings`). El sugerido lleva `processedByCompany` cuando la empresa ya lo procesó.
