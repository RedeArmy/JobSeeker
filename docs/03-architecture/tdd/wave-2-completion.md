# TDD — Cierre de la Ola 2: etapas, notas, acciones masivas, avisos, búsquedas guardadas y denuncias
## Sistema Inteligente de Análisis de Compatibilidad CV-Vacante con CRM de Postulaciones

| Campo | Valor |
|---|---|
| **Estado** | 🟡 En revisión — construido el 10-dic-2026 (excepto el efecto de denunciar un perfil, TD-087); §2.1 confirmado por el responsable |
| **Versión** | 0.2 — construido |
| **Fecha** | 10 de diciembre de 2026 |
| **Documentos relacionados** | `ats-tracker-modules.md` §11 (D1, D2, D5), BR-TRACK-02, BR-TRACK-03, BR-VIS-03, `notifications.md`, `job-module.md` §10.5, `architecture-review-2026-11/01-competencia-y-requerimientos.md` (REQ-R-01 a R-06, REQ-C-02, REQ-P-05), ADR-0022, ADR-0033 |

> La revisión del 10-dic-2026 comparó las Olas 1 y 2 con sus requisitos y encontró lo que no se había construido. Este documento define cada pieza; el orden de §9 se siguió y cada pieza tiene su apartado «Construido».

---

## 1. Qué falta y por qué

| Requisito | Prioridad | Estado hoy |
|---|---|---|
| REQ-R-01 Etapas configurables | Must | Las cuatro columnas son fijas (`NEW`, `REVIEW`, `INTERVIEW`, `OFFER`) |
| REQ-R-02 Notas internas por postulación | Should | No existen |
| REQ-R-05 Acciones masivas | Should | No existen |
| REQ-R-06 Plantillas de aviso por etapa | Should | El aviso de cambio de estado es una plantilla fija |
| REQ-C-02 Búsquedas guardadas con alertas | Should | No existen |
| REQ-P-05 Denuncia y moderación de abuso | Should | No existe |
| Lectura del CV (PRD §7.2) | — | Solo se sube el archivo; se **quita del alcance** (§7) |

REQ-R-03 (motivo de descarte codificado) **ya está construido** (`rejection_reason`, catálogo de cuatro valores).

## 2. Etapas (REQ-R-01)

### 2.1 Qué decidió el responsable y qué falta
Dijo: «plantilla neutra ya definida; realizar el análisis para definirla; esta plantilla será vista tanto por el reclutador como por el candidato». Se interpreta así:

- La **plantilla neutra** son las columnas públicas, iguales para todos y visibles para ambas partes (BR-TRACK-03, D1): *Recibida, En revisión, Entrevista, Oferta*, y los finales *Contratado, No continúa, Retirada*.
- Lo configurable es lo que BR-TRACK-03 ya decidió: **estados internos dentro de cada columna**, que solo ve el reclutador. El candidato ve la columna a la que pertenecen.

**Confirmado por el responsable (10-dic-2026):** las columnas públicas son **fijas de momento**; el reclutador no las renombra ni añade, porque eso contradice BR-TRACK-03 y haría que cada vacante mostrara un tablero distinto al candidato.

### 2.2 Diseño
- Tabla `pipeline_substages` (`ats`): `id`, `job_posting_id`, `stage` (una de las cuatro columnas), `name` (hasta 60 caracteres), `position`, fechas. Hasta **8 por columna y 24 por vacante**.
- `applications.substage_id` nulo por omisión: sin estado interno, la postulación está «en la columna». Clave foránea con índice (la prueba de claves foráneas lo exige).
- Mover una postulación a un estado interno la mueve también a su columna. Borrar un estado interno deja sus postulaciones en la columna, sin estado interno.
- **Casos de uso** (carpetas nuevas de `ats`): `managesubstages` (alta, renombre, orden y baja, solo quien gestiona la vacante) y la ampliación de `changeapplicationstage` con un estado interno opcional.
- **El candidato no ve nada nuevo:** `tracker` sigue leyendo solo la columna (BR-TRACK-03). Una prueba de integración lo comprueba con una postulación en un estado interno.
- La plantilla por omisión no necesita filas: un estado interno solo existe si el reclutador lo crea.

### 2.3 Construido (10-dic-2026)

- **Tablas** `pipeline_substages` y `application_substages` (`V20261210110000__ats_create_pipeline_substages.sql`), con RLS; no entran en la exportación de datos del candidato porque son del reclutador.
- **Casos de uso:** `managesubstages` (alta, renombre, orden y baja), `listsubstages` (los estados y la etiqueta de cada postulación, una sola consulta por lote) y la ampliación de `changeapplicationstage` con `substageId`: cambiar de columna reemplaza la etiqueta, y pedir la misma columna con un estado solo cambia la etiqueta.
- **API:** `GET/POST /api/v1/ats/jobs/{id}/substages`, `PUT/DELETE …/substages/{substageId}`, `PUT …/substage-order` y `substageId` opcional en `PUT /api/v1/ats/applications/{id}/stage`. Detrás de `RecruiterMoves.authorize`, igual que los demás movimientos.
- **Regla:** BR-TRACK-06 en `business-rules.md`. Una prueba de integración comprueba que el candidato no recibe la etiqueta en su tracker.
- **Pendiente de este bloque:** las pantallas (hoy solo API, como en los sub-pasos anteriores de `ats`) y mostrar la etiqueta en el detalle y las tarjetas del pipeline; hoy la entrega `listsubstages`.

## 3. Notas internas por postulación (REQ-R-02)
- Tabla `application_notes`: `id`, `application_id`, `author_account_id`, `body` (hasta 2 000 caracteres), `created_at`, `updated_at`.
- **Quién las ve:** quien gestiona la vacante (`PostingAccess`), y por tanto el respaldo que hereda sus vacantes. **Compartirlas con toda la empresa llega con la Ola 3** (decisión D38 de `direct-messaging-and-talent-discovery.md`), porque hoy un colega de la empresa no gestiona vacantes ajenas y cambiar eso es una regla nueva (BR-VIS-03).
- El **candidato nunca las ve** y no entran en la exportación de sus datos (alineado con D24).
- Se anonimizan con la postulación (BR-DATA-05): el texto se vacía y la fila queda con la fecha.
- Casos de uso: `manageapplicationnotes` (alta, edición y borrado por su autor) y `listapplicationnotes`. Sin menciones: no se construyen.
- Auditoría (REQ-P-04): se registra quién las lee y escribe, sin el texto.

### 3.1 Construido (10-dic-2026)

Tabla `application_notes` (con RLS), `manageapplicationnotes`, `listapplicationnotes` y `eraseapplicationnotes` (enganchado al evento `profile.anonymized`), API `GET/POST /api/v1/ats/applications/{id}/notes` y `PUT/DELETE …/{noteId}`, y la sección de notas del detalle. Regla BR-TRACK-07. Una nota ajena (de otro gestor de la vacante) se ve pero no se toca. El texto vaciado por la anonimización se muestra como «nota vaciada».

## 4. Acciones masivas (REQ-R-05)
- Caso de uso `bulkchangeapplications`: **mover de etapa** o **descartar con motivo** hasta **50** postulaciones de **una** vacante por petición.
- **Cada postulación se procesa como si fuera sola**: su propia versión (*compare-and-set*), su propio evento y su propio aviso. Una que falla (versión vieja, estado no válido) no detiene las demás.
- La respuesta devuelve el resultado **por postulación** (`OK`, `STALE_STATE`, `INVALID_TRANSITION`…), nunca un éxito global.
- Exige confirmación en la pantalla y su propia política de límite de tasa (ADR-0011). Detrás de la bandera `bulk-application-actions`, nacida `OFF` (ADR-0033).
- Los avisos al candidato siguen **uno por postulación**, con el agrupamiento de avisos no leídos que ya existe (`notifications.md` §12).

## 5. Mensajes por etapa (REQ-R-06)
- **Cambio respecto al primer análisis.** Se pensó añadir el texto al aviso por correo, pero ADR-0022 (aprobado) fija que el correo no lleva texto libre. El mensaje se muestra **dentro de la aplicación**, en la postulación del candidato, y el aviso sigue siendo el de siempre.
- Tabla `stage_messages` (`ats`): `job_posting_id`, `stage`, `body` (hasta 500 caracteres), una fila por vacante y columna. Solo texto plano, sin marcadores ni HTML: lo redacta un tercero y se pinta con `th:text`.
- El reclutador lo gestiona por API (`/api/v1/ats/jobs/{id}/stage-messages`) y en el tablero; el candidato lo lee de `tracker` (`GET /api/v1/tracker/applications/{id}/stage-message` y su pantalla), solo de su propia postulación y mientras esté en proceso. Nunca incluye el motivo interno del descarte (BR-TRACK-03).
- Reglas: BR-TRACK-09.

## 6. Búsquedas guardadas con alertas (REQ-C-02)
- Tabla `saved_job_searches` (`job`): `id`, `account_id`, `query` y filtros tal como los usa `searchjobpostings`, `frequency` (`DAILY` o `WEEKLY`), `last_sent_at`. Hasta **10 por cuenta**.
- Caso de uso `runsavedjobsearchalerts`, disparado por un proceso programado con candado (TD-072): ejecuta cada búsqueda **como la persona** (respeta `hideIfNotEligible` y BR-JOB-11) y envía **un solo resumen** si hay vacantes publicadas después de `last_sent_at`.
- Va por el correo con el *outbox* y una categoría propia de preferencias con baja de un clic (ADR-0022). Sin resultados no se envía nada. Detrás de la bandera `saved-search-alerts`, nacida `OFF`.
- **No cruza módulos:** el aviso lo envía `auth` por los puertos de notificación que ya existen.
- Anonimizar la cuenta borra sus búsquedas.

### 6.1 Construido (10-dic-2026)

- **`job`:** tabla `saved_job_searches`, casos de uso `managesavedjobsearches`, `listsavedjobsearches`, `runsavedjobsearchalerts` y `erasesavedjobsearches`, API (`/api/v1/job/saved-searches`), pantalla `/app/jobs/searches`, proceso programado cada hora con candado y borrado al anonimizar (`profile.anonymized`). Bandera `saved-search-alerts`, nacida apagada. Regla BR-JOB-28.
- **`auth`:** aviso nuevo `SAVED_SEARCH_DIGEST` en una categoría de correo propia, `JOB_ALERTS`, que la persona puede apagar o darse de baja con un clic. El texto del aviso no lleva el texto buscado ni datos de vacantes (ADR-0022).
- **Decisiones de diseño:** la revisión busca **solo por texto**, sin consultar el modelo (una alerta no debe costar una llamada de IA por revisión); se ejecuta **como la persona** y por eso respeta su visibilidad; la última revisión avanza siempre, así una vacante no se cuenta dos veces. No incluye filtros de salario ni «solo abiertas» elegible por la persona (siempre solo abiertas).

## 7. Denuncia y moderación (REQ-P-05)
- **Qué se puede denunciar en esta ola:** una vacante y un perfil de candidato. La mensajería de la Ola 3 reutiliza el mismo mecanismo (D28).
- **Dónde vive:** en `auth`, junto a los operadores y la auditoría. Es administración de la plataforma, no negocio de ningún otro módulo; un módulo nuevo exigiría un ADR y no se justifica por una tabla y dos casos de uso. Si la Ola 3 prefiere `messaging`, se mueve sin cambiar el contrato.
- Tabla `abuse_reports`: `id`, `reporter_account_id`, `target_kind` (`JOB_POSTING`, `PROFILE`), `target_id`, `reason` (catálogo cerrado: fraude, contenido ofensivo, datos falsos, otro), `note` (hasta 500), `status` (`OPEN`, `DISMISSED`, `ACTIONED`), `resolved_by`, fechas. **Un reporte abierto por persona y objetivo.**
- Casos de uso: `reportabuse`, `listabusereports` y `resolveabusereport`, estos dos solo para operadores y con auditoría (REQ-P-04).
- **Acción del operador:** descartar, o retirar el objetivo (cerrar la vacante, `SUSPENDED` para el reclutador). Retirar un perfil no borra nada: lo deja no descubrible.
- El reporte **no revela al denunciante** al denunciado. Límite de tasa propio contra el abuso del propio mecanismo.
- Pantalla de operadores `/app/operator/reports`, en la línea de las que ya existen.

### 4.1 y 5.1 Construido (10-dic-2026)

- **Acciones masivas:** `bulkchangeapplications` (no transaccional a propósito: cada postulación pasa por el caso de uso individual en su propia transacción), API `POST /api/v1/ats/jobs/{id}/applications/bulk`, bandera `bulk-application-actions` nacida apagada y regla BR-TRACK-08. **Pantalla (TD-088, pagada):** `BulkScreenController` y `ats/bulk.html`, cargada en el tablero; elegir, confirmar (cuántas se afectan) y resultado por postulación; sin la bandera no pinta nada.
- **Mensajes por etapa:** tablas `stage_messages`, casos de uso `managestagemessages`, `liststagemessages` y `getstagemessage` (`ats`) y `getmystagemessage` (`tracker`), API y pantallas en ambos lados, regla BR-TRACK-09.

### 7.1 Construido (10-dic-2026)

- **`auth`:** tabla `abuse_reports`, casos de uso `reportabuse`, `listabusereports` y `resolveabusereport`, API (`POST /api/v1/moderation/reports`, `GET /api/v1/admin/moderation/reports`, `POST …/{id}/resolution`) y pantallas (`/app/report` y `/app/operator/reports`, con el enlace «Denunciar esta vacante» en la vacante). Política de límite propia `report` (5 por hora y cuenta). Reglas BR-MOD-01 a 04.
- **Actuar sobre una vacante:** `auth` publica `moderation.report_actioned` con el tipo y el identificador del objetivo, sin quién denunció; `job` lo consume y cierra la vacante (`closereportedjobposting`, iniciador del sistema). Es idempotente.
- **Perfiles (TD-087, pagada el 11-dic-2026):** `cv` consume el evento (`hidereportedprofile`) y guarda el retiro en `candidate_profile_moderation`, aparte de `discoverable`, que es de la persona y puede volver a activar. La foto del perfil entrega `discoverable` efectivo (la elección y no retirado) y se publica `candidate.discoverability_changed`, así que `matching` lo saca de los sugeridos al instante. **Un operador puede devolverlo (TD-089, pagada el 11-dic-2026, BR-MOD-05):** `DELETE /api/v1/admin/moderation/profiles/{profileId}/removal` y un botón «Devolver a los sugeridos» en la cola de atendidas, auditado y publicando el mismo evento de descubribilidad. El identificador del objetivo es el id opaco del perfil de candidato, el mismo que ve el reclutador en los sugeridos.

## 8. Lectura del CV: se quita del alcance
- El PRD prometía «carga y estructuración de CV» y el modelo tiene `candidate_skills.source = PARSED_CONFIRMED`, pero **solo se sube el archivo**. Leerlo exige una librería de extracción de texto (no hay una en el proyecto: `openhtmltopdf-pdfbox` solo genera) y una decisión sobre IA y datos personales (ADR-0025, sin escribir).
- **Decisión del responsable (10-dic-2026):** se quita de las Olas 1 y 2 y pasa a la Ola 3.
- Se corrigen el PRD §7.2 y la nota de `data-model.md`. **Se conserva** el valor `PARSED_CONFIRMED` en la restricción de la base: quitarlo sería una migración sin ganancia, y la Ola 3 lo usará.

## 9. Orden de construcción

| # | Pieza | Depende de | Sprints (est.) |
|---|---|---|---|
| 0 | Archivado automático (construido en esta rama, `job-module.md` §10.10) | — | hecho |
| 1 | ✅ Etapas con estados internos (§2) | — | 1 |
| 2 | Notas internas (§3) | — | 0.7 |
| 3 | Denuncia y moderación (§7) | — | 0.7 |
| 4 | Acciones masivas (§4) | 1 | 0.7 |
| 5 | Plantillas de aviso (§5) | 1 | 0.5 |
| 6 | Búsquedas guardadas con alertas (§6) | — | 1 |
| | **Total** | | **≈ 4.6** |

Son estimaciones de un solo desarrollador, no mediciones. El orden pone primero lo que otras piezas necesitan (1) y lo que la Ola 3 reutiliza (3).

## 10. Qué cambia de las reglas ya escritas
- **BR-TRACK-03:** sin cambio. Es la regla que este diseño aplica.
- **Reglas nuevas** para `business-rules.md` al construir cada pieza: estados internos (`BR-TRACK-06`), notas (`BR-ATS-*`), límite de acciones masivas, plantillas, búsquedas guardadas y denuncias (`BR-MOD-*`).
- **`ats-tracker-modules.md` §11 D2** (etapas fijas en la Ola 1) queda cumplida: la Ola 2 añade los estados internos.
