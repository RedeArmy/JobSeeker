# TDD — `matching-module`
## Sistema Inteligente de Análisis de Compatibilidad CV-Vacante con CRM de Postulaciones

| Campo | Valor |
|---|---|
| **Estado** | 🟡 En revisión — depende de ADR-0017 y ADR-0019, **aprobados con condiciones el 23-nov-2026**; sus controles de aceptación (C1 a C5 y D1 a D4) entran en el orden de entrega |
| **Versión** | 1.4 — §16: la sugerencia del vínculo de una pregunta (BR-APPQ-04) |
| **Fecha** | 23-nov-2026 |
| **Documentos relacionados** | ADR-0017 (diseño del motor), ADR-0018 (embeddings), ADR-0019 (taxonomía), ADR-0016 (bandeja de salida), ADR-0003, `03-lld.md` §2, `02-hld-system-design.md` §4 y §5, `tdd/cv-module.md` §7, BR-MATCH-01 a 10, BR-VIS-01 a 08, BR-ELIG-06, BR-CAND-07, NFR-PERF-01, 04 y 07, NFR-AVAIL-02 |

---

## 1. Qué cubre este documento

El *Technical Design Document* del módulo `matching`: el motor de compatibilidad que es el diferenciador del producto (~5 sprints de la Ola 1, `roadmap-and-release-plan.md` §3). Las **decisiones** del motor están en el ADR-0017 y la fórmula por dimensión en `03-lld.md` §2.3; aquí se fija **cómo se construye**: casos de uso, piezas, tablas, configuración, pruebas y orden de entrega. Es el documento que, según la regla del proyecto, **nombra las carpetas de casos de uso** de `matching` (hoy solo existe `calculatecompatibilityscore`).

### 1.1 Qué entra y qué no

| Entra | Fuera, con su dueño |
|---|---|
| Embeddings de perfiles y vacantes, su cola y su frescura | Etiquetado de los 300 pares, métricas P@K y NDCG y la prueba contrafactual en CI: bloque «Arnés de evaluación del matching» (+1 sprint), que consume lo que este módulo expone |
| Puntaje por dimensión, agregación, calibración, explicación y «qué pasaría si» | Verificación del reclutador, cuota diaria de perfiles y datos de contacto enmascarados (ADR-0025 y bloque de verificación) |
| Almacenamiento del score vigente, fotos y copia del perfil al postular | La interfaz del desglose y de los sugeridos: se diseña con `ats` y `tracker` |
| Sugerencia de candidatos por vacante (BR-MATCH-06 a 09) | Elegibilidad y screening: son de `job` y **nunca** alteran el score (BR-ELIG-06) |
| Migración de `algorithm_version` por lotes | La taxonomía de habilidades: ADR-0019, dueño `cv` |

## 2. Reparto de responsabilidades

| Pieza | Dónde | Por qué allí |
|---|---|---|
| Dimensiones, agregador, calibrador, plantillas de explicación | `matching`, `domain.service` | Aritmética pura y sin Spring: es lo más probado y lo más cambiante (ARCH-01) |
| Casos de uso y puertos | `matching`, `application.usecase.<caso>` | Un caso de uso por carpeta; el límite transaccional es el caso de uso |
| Lectura de perfil y de vacante | `infrastructure.adapter.out.cv` y `…out.job` | Convierten la lectura pública de `cv` y `job` en la **proyección propia** de `matching` (`CandidateSignals`, `JobSignals`): ningún tipo de otro módulo entra al dominio (ARCH-04, capa anticorrupción) |
| Cliente de embeddings | `infrastructure.adapter.out.ai` | Spring AI confinado aquí (ADR-0014); Ollama por defecto, con `truncate=false` y `num_ctx` explícito (ADR-0018) |
| Vectores, scores y cola | `infrastructure.adapter.out.persistence` | JDBC con pgvector; ninguna entidad JPA fuera de aquí (ARCH-07) |
| Caché de scores | `infrastructure.adapter.out.cache` | Redis, clave por huella de entrada (ADR-0017, decisión 8) |
| Consumidores de eventos | `infrastructure.adapter.in.event` | Reciben `ProfileUpdated`, `JobPostingUpdated`… desde la bandeja, idempotentes (ADR-0016) |
| Controladores (`/api/v1/matching/**`) | `infrastructure.adapter.in.web` | ARCH-08 |

## 3. Modelo de dominio

Registros inmutables en `domain.model`, sin Spring ni JPA (la forma ya está en `03-lld.md` §2.1):

| Tipo | Contenido |
|---|---|
| `DimensionScore` | dimensión, puntaje 0–1, si estaba disponible, peso y la evidencia que lo explica |
| `ScoreBreakdown` | las seis dimensiones, la afinidad semántica calibrada, `α` y `completeness` |
| `CompatibilityScore` | candidato, vacante, puntaje 0–100, desglose, `AlgorithmVersion`, huella de entrada, fecha |
| `AlgorithmVersion` | versión del código, modelo de embeddings, *hash* de pesos y *hash* de calibración |
| `Weights` y `Calibration` | pesos por dimensión (suman 1 tras renormalizar) y parámetros `(a, b)` por modelo |
| `CandidateSignals` / `JobSignals` | proyecciones de lectura: habilidades enlazadas o en texto, años relevantes, nivel educativo, idiomas, ubicación, modalidad, **salario con moneda y periodo** |

**Cambios respecto a `03-lld.md` §2.3**, que es anterior a decisiones posteriores:

- **Salario:** solo se comparan importes de la **misma moneda** llevados al mismo periodo (anual = 12 × mensual); con monedas distintas la dimensión se **excluye** y el desglose lo dice (BR-MATCH-10, BR-CAND-07, BR-JOB-21).
- **Habilidades:** coincidencia por `skill_id` normalizado (ADR-0019) y, si falta, por similitud de embeddings con `τ_skill`; el requisito sin enlace sigue puntuando.
- **Educación:** `educationLevel` es el catálogo cerrado de `data-model.md` §4.3; el nombre de la institución **no** entra.
- **Ubicación y modalidad:** los valores son los catálogos cerrados `REMOTE`, `HYBRID`, `ONSITE` (`tdd/cv-module.md` §3.1).

Propiedades que se prueban sobre el agregador (§9): `0 ≤ overall ≤ 100`; monotonía (añadir una habilidad que cubre un requisito nunca baja el score); idempotencia; los pesos suman 1 tras renormalizar.

## 4. Casos de uso

Carpetas de `matching-module/src/main/java/com/usac/jobseeker/matching/application/usecase/`.

| Carpeta | Disparo | Qué hace | Puertos de salida principales |
|---|---|---|---|
| `calculatecompatibilityscore` (existe) | Lectura bajo demanda o evento | Lee señales y vectores ya calculados, aplica dimensiones, agrega, escribe el vigente, escribe foto si corresponde y cachea. **No llama a Ollama.** Si falta un vector, devuelve `PENDING_EMBEDDING` | `CandidateSignalsReader`, `JobSignalsReader`, `EmbeddingVectorPort`, `ScoreStorePort`, `ScoreCachePort`, `WeightsProvider`, `CalibrationProvider` |
| `embedentity` | Bandeja: cambio de contenido de perfil o vacante | Construye la representación canónica, compara su *hash* con el guardado y llama a Ollama **solo** si cambió; guarda vector, modelo, `embedding_truncated` y fecha | `CanonicalProfileReader`, `EmbeddingClientPort`, `EmbeddingStorePort` |
| `recomputescoresforentity` | Tras `embedentity` | Elige los pares con motivo (postulados activos, vistos recientes) y encola su cálculo | `ReasonedPairsPort`, `WorkQueuePort` |
| `explainscore` | El usuario abre el desglose | Plantillas deterministas sobre el desglose y «qué pasaría si» (REQ-C-01) sobre el mismo agregador | los de `calculatecompatibilityscore` |
| `suggestcandidatesforjob` | El reclutador abre los sugeridos | Pipeline de tres etapas del ADR-0017 con filtros de descubribilidad, cuenta activa y exclusión, y desempate `OPEN_TO_WORK` | `CandidateRetrievalPort`, los de `calculatecompatibilityscore` |
| `purgeexpiredprofileviews` | Lote diario (03:30) | Borra por tandas el registro de perfiles vistos anterior al plazo de retención: 90 días por defecto, configurable y nunca menor que la ventana de la cuota (TD-035) | `ProfileViewRetentionPort` |
| `migratealgorithmversion` | Operación | Reprocesa por lotes, empezando por los postulados activos, mostrando la versión por fila | `ScoreStorePort`, `WorkQueuePort` |
| `getapplicantscores` | **Construido (sub-paso 4 de `ats`, 28-nov-2026).** El pipeline pide los puntajes de sus postulantes; solo lee lo guardado, sin cálculo ni llamada al modelo, y un par sin puntaje sale `PENDING` | Por lotes, para una vacante y sus perfiles: puntaje vigente con desglose y el de la postulación (`tdd/ats-tracker-modules.md` §5) | `ScoreStorePort` |
| `snapshotapplicationprofile` | Al postular, dentro de la transacción de `ats` (TD-040) | Guarda la copia inmutable del perfil canónico y la foto del score de ese momento (ADR-0017, decisión 9) | `ApplicationSnapshotPort` |

Los demás casos de uso (consulta del desglose para el reclutador, filtros de exclusión) se nombran con el TDD de `ats`, que es quien los consume. **No se crean carpetas antes de que su sub-paso las implemente.**

## 5. Datos

Las tablas son de `matching` salvo lo indicado (ADR-0027: cada contexto es dueño de las suyas).

| Tabla | Para qué | Notas |
|---|---|---|
| `compatibility_scores_current` | Score vigente por par `(candidato, vacante)`, con *upsert* | Reemplaza el histórico por recálculo de `data-model.md` §4.7 |
| `compatibility_score_snapshots` | Fotos: al postular, al cambiar de etapa, al cambiar `algorithm_version` y muestras | Retención 24 meses; se anonimiza con la cuenta (BR-DATA-05) |
| `application_profile_snapshots` | Perfil canónico inmutable al postular | Su texto libre es un dato derivado de la persona aunque se hayan excluido nombre y contacto. Al anonimizar la cuenta, `canonical_text` y `canonical_hash` pasan a `NULL` y la fila queda como metadato (postulación, `algorithm_version`, fecha); ver D5 |
| `matching_work_queue` | Cola de trabajos (embeber, recalcular) con `FOR UPDATE SKIP LOCKED`, reintentos con espera creciente y variación aleatoria | Misma técnica que la bandeja del ADR-0016 |
| `profile_embeddings` y `job_embeddings` | Vectores con su modelo, *hash* y fecha, y la copia de `discoverable` / `published` para el índice HNSW parcial | Propias de `matching` (decisión D1, resuelta); sin clave foránea a otro contexto; `data-model.md` §4.7.1 |

**Frescura.** Los objetivos del ADR-0017 (decisión 10) se miden con tres métricas: edad del trabajo más viejo de la cola, tiempo hasta score actualizado tras la edición (histograma) y pares en `PENDING_EMBEDDING`. La regla de alerta de NFR-OBS-04 se escribe con ellas.

## 6. Configuración

Nada se codifica en una constante (BR-MATCH-05): pesos por dimensión, `α`, umbrales `τ`, el tope de recuperación (200), el *top-N* máximo (50), la ventana de agrupación de ediciones y la retención de fotos van en `jobseeker.matching.*`, con valores por defecto del ADR-0017. Al arrancar se calculan el *hash* de pesos y el de calibración y se registran; un cambio de configuración **produce otra `algorithm_version`**, no una mutación silenciosa. Los parámetros de calibración viven por modelo de embeddings.

## 7. API

Las rutas heredan las convenciones de `api-contract-overview.md`; el contrato lo genera springdoc (ADR-0010).

| Método y ruta | Quién | Política de límite | Errores clave |
|---|---|---|---|
| `GET /api/v1/matching/jobs/{id}/score` | candidato, sobre vacantes visibles para él (BR-VIS-01) | lectura | `404` si no es visible, `202 SCORE_PENDING` si el vector aún no existe |
| `GET /api/v1/matching/jobs/{id}/suggestions?size≤50` | reclutador **verificado y propietario** (BR-ACCT-11, BR-VIS-03) | política `suggestions` (10/min), más la cuota de 200 perfiles únicos por 24 h | `403` `RECRUITER_NOT_VERIFIED` o `RECRUITER_SUSPENDED`, `404` si la vacante no es suya, `409` si no está publicada, `429 QUOTA_EXCEEDED`; `200` con `PAUSED` en `REVIEWING` y `PENDING_EMBEDDING` sin vector. Cada candidato lleva su puntaje con desglose por dimensión, `α`, completitud, disponibilidad visible y una tarjeta enmascarada; sin coseno crudo (ADR-0017), `calibrated` y `algorithmVersion` en la respuesta |

El desglose lleva `completeness`, `α` y la marca de **no calibrado** mientras no exista la calibración (ADR-0017, decisión 5). El coseno bruto no aparece en ninguna respuesta.

## 8. Rendimiento y degradación

- **NFR-PERF-01:** score visible en ≤ 2 s con caché y ≤ 5 s sin ella; como el caso de uso no llama a Ollama, el camino sin caché es lectura más aritmética.
- **NFR-PERF-04:** sugeridos en ≤ 3 s sobre 10⁴ perfiles descubribles; el índice HNSW parcial y los 200 recuperados lo permiten. Con `hnsw.iterative_scan = relaxed_order` para los filtros residuales (`02-hld-system-design.md` §5.2) y el índice siempre tomado (`enable_sort = off` local, TD-R68). Medido con carga en `docs/05-engineering/load-testing.md`: p95 de 1,6 s a 100 personas en la VM de desarrollo. Se **mide** con vectores reales: la medición de pgvector del ADR-0018 fue sobre un corpus semisintético y es una cota optimista (`data-model.md` §6).
- **NFR-AVAIL-02:** con Ollama caído se sirve el último score con aviso; la cola acumula y se vacía al volver. No se calcula con datos a medias.

## 9. Pruebas

- **Dominio:** pruebas unitarias sin Spring de cada dimensión y del agregador, con los casos de borde de `03-lld.md` §2.3 (sin requisitos, rango de un solo punto, monedas distintas).
- **Propiedades** (monotonía, idempotencia, límites, pesos que suman 1): con un generador de datos aleatorios. `03-lld.md` propone **jqwik**; es una dependencia nueva y por la regla del proyecto necesita decisión registrada (D2).
- **Adaptadores:** Postgres 17 con pgvector real (Testcontainers) para vectores, *upsert* del vigente y la cola, incluida la concurrencia de varios trabajadores; Ollama sustituido por un doble que verifica `truncate=false` y el `num_ctx` enviados.
- **Contrato con `cv` y `job`:** que `CandidateSignals` y `JobSignals` se construyen solo con lo que sus lecturas devuelven y que ni nombre, foto, contacto ni institución llegan al dominio.
- **Equidad:** la prueba contrafactual (cambiar nombre, género o institución no mueve el puntaje más del umbral) corre en el arnés; aquí se prueba que la representación canónica **no contiene** esos campos.
- **Privacidad:** ni el log, ni las etiquetas de métricas, ni la carga de los eventos contienen datos del perfil (BR-DATA-01).
- **Frescura:** una prueba de integración que edita un perfil y comprueba que el score se actualiza dentro del objetivo con un Ollama de prueba.
- **Reglas de arquitectura:** ARCH-01 a 14; `matching` no es dependencia de `cv` ni de `job` (ARCH-06).

## 10. Orden de entrega

| Sub-paso | Entrega | Depende de |
|---|---|---|
| 1 | Dominio puro: dimensiones, agregador, calibrador y explicación, con las pruebas de propiedades | ADR-0017 aprobado, D2 |
| 2 | `calculatecompatibilityscore` con puertos y dobles en memoria; `compatibility_scores_current` y caché | 1 |
| 3 | ✅ **Perfiles (24-nov-2026) y vacantes (25-nov-2026).** `embedentity` para perfiles y vacantes, la cola, el trabajador, el adaptador de Ollama y los adaptadores de lectura de `cv` y `job`. Detalle y desvíos de este documento en §10.1 | `cv` sub-paso 5 (`getprofilesnapshot`), TDD de `job`, ADR-0018 con modelo definitivo |
| 4 | `recomputescoresforentity` y los consumidores de la bandeja | 3 |
| 5 | `explainscore` y el «qué pasaría si»; el endpoint del score | 2 |
| 6 | `suggestcandidatesforjob` y el índice HNSW parcial. **Debe exigir que el reclutador sea `VERIFIED`** (`403 RECRUITER_NOT_VERIFIED`) y respetar la cuota diaria de perfiles vistos (`429 QUOTA_EXCEEDED`, REQ-R-10 y REQ-R-11): es el control central contra el raspado de datos de candidatos (amenaza T-N1). **Hecho:** acceso y cuota en el PR #42 (TD-R27, ADR-0029), recuperación sin pérdidas en el #43 (TD-R28) y puntaje, prioridad, exclusión y tarjeta en el #44 (TD-R29, §10.2) | 3, D1, TD-032 |
| 7 | `snapshotapplicationprofile` y `migratealgorithmversion` | postulación mínima de `ats` |
| — | Normalización de habilidades en el cálculo | ADR-0019 aprobado y el caso de uso de `cv` |

### 10.1 Sub-paso 3 (perfiles y vacantes): qué se construyó y en qué se desvió de este documento

Se construyó el camino completo de un perfil, de la edición en `cv` al vector: el consumidor de la bandeja, la cola, el trabajador, el cálculo con su *hash*, el cliente de Ollama y la capa anticorrupción hacia `cv`. Decisiones que la primera versión de este documento no tenía:

- **Dos casos de uso y un trabajador, no uno.** `HandleProfileEvent` es rápido y no llama al modelo: encola el cálculo o, si la cuenta se anonimizó, borra el vector en el acto. `EmbedProfile` hace el cálculo, y `ProcessEmbeddingQueue` es la pasada del trabajador. Así la bandeja nunca espera al modelo, y un Ollama caído no consume los intentos de la bandeja: la cola reintenta con retroceso y acumula (NFR-AVAIL-02), y queda en FAILED solo tras agotar los suyos o ante un rechazo que no mejora reintentando.
- **Nivel disparado.** El evento solo dice «esta cuenta cambió»; el cálculo relee el estado actual por `cv`. Diez ediciones seguidas son **una fila** de la cola (única por cuenta) y un solo cálculo, y una petición que llega mientras el trabajo corre sube su generación, de modo que no se pierde: al terminar, el trabajo se libera para ejecutarse otra vez en vez de borrarse.
- **La ventana de 30 s** (ADR-0017, decisión 10) es el `not_before` de un `profile.updated`; un cambio de descubribilidad se pide sin espera, porque ocultar un perfil debe notarse en segundos. El trabajador sincroniza la descubribilidad **antes** de llamar al modelo, no después.
- **La representación canónica** es determinista (mismo texto aunque `cv` entregue las listas en otro orden) y solo semántica: titular, habilidades, experiencia, formación, certificaciones, proyectos e idiomas. País, modalidad, jornada, reubicación y salario son dimensiones estructurales y **no entran**: cambiarlos recalcula el puntaje sin volver a llamar a Ollama. Si excede el presupuesto de caracteres se reduce con una estrategia fija y registrada (acortar descripciones, quitar las de proyectos, cortar al final) y el vector se marca `embedding_truncated`; con `truncate=false` nunca se recorta en silencio.
- **Una lápida para la anonimización.** `profile_embedding_accounts` liga cuenta y perfil dentro de `matching`, porque los eventos traen la cuenta y, una vez anonimizado el perfil, `cv` ya no puede decir cuál era. La anonimización pone una lápida, aunque `matching` no conociera la cuenta, y toda escritura de vector o de descubribilidad lo comprueba **en la propia sentencia**: un cálculo que ya estaba en curso cuando llegó la anonimización no puede dejar nada (BR-DATA-05). Hay pruebas de los dos órdenes posibles.
- **Cliente HTTP directo, sin Spring AI.** Este documento decía «Spring AI confinado aquí». Se habla con Ollama por HTTP porque lo que ADR-0018 exige (`truncate=false`, `num_ctx`, `keep_alive`, el error que clasifica cada fallo) debe ser explícito y probable con un servidor de prueba, y no se añade una dependencia. El puerto es `EmbeddingClientPort`; si Spring AI se necesita más adelante, entra en la misma carpeta sin tocar el resto.
- **Solo texto redactado sale hacia el modelo.** `EmbeddingClientPort.embed` recibe un `EmbeddableText`, que únicamente se construye redactando (TD-021). El *hash* es el del texto redactado, y el modelo forma parte de la comparación: cambiar de modelo vuelve a embeber.
- **El trabajador tiene su propio hilo.** Se configuró un planificador con cuatro hilos (TD-002): una llamada lenta a Ollama no retrasa el sondeo de la bandeja.
- **Rechazo frente a no disponible.** Un 4xx de Ollama o un vector de otra dimensión que la columna es un rechazo (FAILED, sin gastar intentos); un 5xx, un 429, un tiempo agotado o una conexión rechazada es «no disponible» y se reintenta. Ningún mensaje de error cita el texto del perfil.

**Lado de la vacante (TD-028, 25-nov-2026).** `embedentity` calcula también el vector de una vacante, con las mismas piezas y sin duplicar el trabajador:

- **Una sola cola y un solo trabajador.** `matching_work_queue` admite `entity_type` `PROFILE` y `JOB`; el trabajo lleva su tipo y su clave (la cuenta de un perfil o el identificador de una vacante) y `ProcessEmbeddingQueue` despacha a `EmbedProfile` o a `EmbedJob`. Ventana de agrupación, arrendamiento, retroceso, rechazo frente a no disponible y métrica de frescura son los mismos.
- **`JobSignals` y su lectura.** Es una proyección propia (`published`, `reviewing`, título, descripción y requisitos); la capa anticorrupción `…out.job.JobPostingSignalsReader` la construye con `getjobsignals` y es el único lugar de `matching` que nombra un tipo de `job`. País, modalidad y salario **no entran** en el texto que se embebe y llegarán con el puntaje. `job` no depende de `matching` (ARCH-06); `matching` depende de `job-module` solo desde ese adaptador.
- **Siete eventos, dos clases.** `job.posting_updated` es `CONTENT_UPDATED` y espera la ventana de 30 s; publicar, reabrir, cerrar, archivar, eliminar y cambiar la etapa son `STATE_CHANGED` y se piden sin espera. El consumidor es de nivel disparado: el evento solo despierta, y el cálculo relee la vacante.
- **Las copias se sincronizan antes de llamar al modelo.** Una vacante cerrada o archivada deja de ser candidata al instante y **conserva su vector** (los puntajes ya calculados se siguen pudiendo explicar); una eliminada, o un borrador descartado, también se despublica sin crear una fila vacía si `matching` no la conocía. Solo una vacante **publicada** se embebe: cerrar y reabrir no llama al modelo porque el contenido es el mismo (BR-MATCH-03).
- **`recruiting_stage` es una copia** (migración `V20261125100000`): BR-MATCH-08 saca de la generación de sugeridos a una vacante en `REVIEWING` y esa decisión se toma en `matching` sin leer `job`. No cambia el vector ni la publicación.

**Pendiente de este sub-paso, no implementado:** la medición de **latencia** con un Ollama real (TD-029). El **contrato** del cliente ya se validó contra uno real (`architecture-review-2026-11/08-medicion-ollama-y-bakeoff-embeddings.md` §8, con la prueba repetible `OllamaEmbeddingClientRealTest`); la latencia no se puede medir en la VM de desarrollo porque oculta AVX2. **Sí se hicieron** las métricas de frescura de la cola: histograma `jobseeker_matching_freshness_seconds` (con 120 s como cubo), `jobseeker_matching_queue_oldest_age_seconds` y `jobseeker_matching_queue_depth{status}`, con tres alertas probadas con `promtool` y tres paneles. El tiempo hasta el *score* actualizado y los pares en `PENDING_EMBEDDING` quedan para el sub-paso 4, que es donde existe el score.

### 10.2 Sub-pasos 1 y 6 (puntaje y etapas 2 y 3 de los sugeridos, 25-nov-2026): qué se construyó y en qué se desvió

Se construyó el puntaje explicable y se aplicó a los sugeridos; la recuperación (etapa 1) ya existía. Decisiones y desvíos:

- **Dominio puro (sub-paso 1).** `CompatibilityAggregator` es aritmética sobre señales y un coseno ya calculado, sin llamar a ningún modelo (ADR-0017, decisión 1). Seis dimensiones en `SkillDimensions` (habilidades, idiomas), `ProfileDimensions` (experiencia, formación) y `FitDimensions` (ubicación y modalidad, salario) más la afinidad semántica con `α` visible. `overall = 100 · ((1 − α) · estructurado + α · semántica calibrada)`.
- **Estados de dato, no solo «disponible o no».** Cada dimensión es `AVAILABLE`, `NOT_DECLARED` (el candidato no declaró lo que la vacante pide), `NOT_APPLICABLE` (la vacante no pide nada ahí) o `NOT_COMPARABLE` (salarios en monedas distintas, BR-MATCH-10). **La completitud es la fracción del peso *aplicable* que el candidato declaró**: lo que la vacante no pide no baja la completitud, porque no es culpa del candidato (una vacante sin requisitos medibles daría completitud 0 y no sugeriría a nadie). Es una precisión de la decisión 6 del ADR-0017, formalizada en el ADR-0030.
- **Reglas de cada dimensión** (todas deterministas, con explicación en español): habilidades por nombre normalizado (sin mayúsculas, acentos ni puntuación) con nivel proporcional y la mitad de crédito si no declaró nivel; un requisito obligatorio pesa `mandatoryFactor` (2) veces uno deseable; experiencia como la unión de periodos (dos empleos simultáneos no cuentan doble); formación como el nivel **terminado** más alto (sin fecha de finalización está en curso); modalidad y país con mitad de crédito para híbrido o para quien se reubicaría; salario en la misma moneda y periodo.
- **Sin calibrar hasta tener datos.** `Calibration` es Platt por modelo; sin parámetros (`jobseeker.matching.scoring.calibration`) el coseno se acota a [0, 1] y la respuesta lleva `calibrated: false` (ADR-0017, decisión 5). Es un puntaje **preliminar**: `jobseeker_matching_scoring_calibrated` vale 0 y arranca un aviso en el registro, para que producción sin calibrar no pase inadvertida (ADR-0030). Los pesos, `α`, la completitud mínima (0,5) y el factor de obligatorio son configuración y forman parte de `algorithm_version` por su *hash* (BR-MATCH-05).
- **Etapa 2.** Se recuperan hasta `retrievalCap` (200) candidatos, se lee cada perfil vivo por `cv` (se descarta a quien ya no es descubrible, porque la copia del índice puede ir un evento por detrás), se puntúa y se descarta a quien no llega a la completitud mínima. La cuota (REQ-R-11) cuenta solo lo que finalmente se muestra.
- **Etapa 3: el desempate de BR-MATCH-07 es una tolerancia continua (ADR-0030).** El ADR-0017 lo llama «desempate», mientras que BR-MATCH-07 dice «se priorizan»; con puntajes continuos un desempate exacto casi nunca ocurriría. Un `OPEN_TO_WORK` adelanta a quien le saca menos de `tie-tolerance` puntos (por defecto 1, la resolución del porcentaje mostrado; 0 la desactiva). Se descartaron la prioridad estricta (hunde P@K) y las bandas fijas (saltos en el corte): la tolerancia es transitiva y sin saltos.
- **Exclusión (BR-MATCH-09, BR-VIS-06).** La disponibilidad la pregunta `matching` a `cv` con `getvisibleavailability(candidato, reclutador)`, que ya devuelve `UNSET` a una cuenta excluida: `matching` no reimplementa la regla. El candidato excluyente aparece con `UNSET`, sin prioridad, y con su puntaje normal (BR-CAND-06).
- **Tarjeta enmascarada (REQ-C-07), sin un caso de uso nuevo de `cv`.** `CandidateSignals` ya llega sin nombre, foto, contacto, enlaces ni instituciones; la tarjeta (titular, país, años, formación más alta, hasta cinco habilidades) sale de ahí y el titular pasa por `PiiRedactor`, porque es texto libre. El contacto no es parte de la tarjeta: se entrega después, bajo solicitud, que no existe todavía.
- **`JobSignals` creció** con modalidad, país y salario (que `job` ya entregaba) y la recuperación devuelve la cuenta dueña del perfil (unión con `profile_embedding_accounts`, fuera de la subconsulta ordenada para no perder el índice HNSW, y sin cuentas con lápida).

**No implementado en ese corte** (hecho después, §10.3 y §10.4): la lectura por lotes (TD-039) y la persistencia del puntaje, el recálculo, el endpoint del candidato, `explainscore`, el «qué pasaría si» y `snapshotapplicationprofile` (TD-036). Siguen pendientes: la **calibración** con el protocolo de 300 pares y los controles C1, C2 y C5 (TD-037) y la normalización de habilidades por taxonomía y los años de experiencia *relevantes* (TD-038; los aliases inequívocos ya están, §10.5). El control **C3** (declarar un dato que coincide nunca baja el puntaje) y la monotonía, los límites y la idempotencia sí están probados como propiedades.

**Controles de aceptación de los ADR aprobados con condiciones**, que este orden debe cumplir: C1 (*recall* de la recuperación) en el sub-paso 6; C2 (calibración y evaluación separadas por vacante) y C5 (umbral contrafactual) en el arnés; C3 (declarar un dato que coincide nunca baja el puntaje) en el sub-paso 1; C4 (frescura medida con Ollama real) en el sub-paso 4; D1 a D4 de la taxonomía, con su sub-paso en `cv`.

El **arnés de evaluación** corre en paralelo desde el sub-paso 2 y debe estar antes de calibrar `α` y los parámetros del sub-paso 5.

### 10.3 Lectura por lotes de los recuperados (25-nov-2026, TD-039)

La etapa 2 leía las señales y la disponibilidad de cada recuperado una a una (≈ 12 consultas por candidato). Ahora:

- **Lecturas por lotes** en `auth` (`ResolveActorsUseCase`) y en `cv` (`GetProfileSnapshotsUseCase`, `GetVisibleAvailabilitiesUseCase`), con las mismas reglas que la lectura individual, que pasa a ser el caso de una cuenta.
- **La etapa 2** lee las señales de todos con una llamada y, tras el filtro de completitud, pide la disponibilidad de quienes lo pasaron en otra; un descartado no cuesta ninguna consulta de disponibilidad.
- **Medido** con 200 candidatos en la pila real: p50 de 1.246 ms a 118 ms; el número de sentencias no crece con los perfiles (`JdbcBatchReadsTest`).
- **Protección:** los puertos de salida tienen un método por lotes `default` que pregunta de a uno; `BatchReadsAreOverriddenTest` falla si un adaptador de producción no lo sustituye (`coding-standards.md` §8.1).

### 10.4 Puntaje guardado y recálculo (25-nov-2026, TD-036): qué se construyó y en qué se desvió

Se construyeron los sub-pasos 2, 4, 5 y 7 del orden de entrega (ver `12-lectura-por-lotes-y-persistencia-del-puntaje.md`):

- **Casos de uso** `calculatecompatibilityscore`, `recomputescoresforentity`, `explainscore` (con el «qué pasaría si»), `snapshotapplicationprofile` y `migratealgorithmversion` (que también purga las fotos de más de 24 meses). Comparten `ScoringSources` y `ScoreCalculator` para no repetir las lecturas ni el modelo de puntaje.
- **Tablas** `compatibility_scores_current`, `compatibility_score_snapshots` y `application_profile_snapshots` (migración `V20261126100000`), solo para pares con motivo.
- **API** `GET /api/v1/matching/jobs/{id}/score` (`202 PENDING_EMBEDDING` si falta un vector) y `POST /api/v1/matching/jobs/{id}/score/what-if`.
- **Desvío del ADR-0017 (ADR-0031, aprobado):** no hay caché en Redis por huella; el recálculo corre dentro del trabajador de la cola; el puntaje del candidato se calcula al pedirlo (p50 42 ms).
- **El recálculo recorre también los pares postulados (28-nov-2026, TD-R57):** si al postular faltaba un vector, el puntaje se crea cuando llega, con el motivo `APPLIED`; antes la postulación quedaba pendiente para siempre en el pipeline. `application_profile_snapshots` gana el índice `idx_aps_job`.
- **`ats` la invoca al postular y al cambiar de etapa (27 y 28-nov-2026, TD-040 cerrada):** dentro de la transacción de cada cambio. Su comando lleva la vacante como `UUID` y un motivo propio del caso de uso (`APPLIED`, `STAGE_CHANGED`), porque los tipos del dominio de `matching` no pueden cruzar a otro módulo (ARCH-04).

### 10.5 Aliases de habilidades y herramientas de calibración (25-nov-2026, TD-038 y TD-037)

- **Aliases (parte de TD-038):** una habilidad cubre un requisito si su nombre normalizado coincide o ambos pertenecen al mismo grupo de alias (36 grupos inequívocos en `SkillAliases`: «JS» y «JavaScript», «k8s» y «Kubernetes»). Lo que solo se parece no se une. Es provisional hasta la taxonomía del ADR-0019.
- **Versión del algoritmo:** el cambio altera el puntaje de habilidades, así que `CompatibilityAggregator.CODE_VERSION` pasa a 2 y la migración por lotes recalcula los puntajes guardados con la 1 (BR-MATCH-04).
- **Calibración (TD-037, sigue abierta):** `scripts/eval/matching_eval.py` gana `emit-config`, que emite los parámetros de Platt o se niega si no se cumple el protocolo, y `retrieval-recall` para el control C1. Falta lo único que no se puede construir: pares etiquetados reales.

### 10.6 Revisión de concurrencia y retención (27-nov-2026, TD-043 y TD-035)

- **Lápida de anonimización con candado (TD-043):** guardar el vector o la descubribilidad de un perfil lee la fila de su cuenta `FOR SHARE` dentro de la misma sentencia. Si la anonimización está en curso, la escritura espera a que confirme y lee la versión ya con la lápida; antes leía la foto del inicio de la sentencia y podía reponer un vector recién vaciado. Una prueba intercala ambas operaciones y falla con la guarda anterior.
- **Nombres de persona en el texto que se embebe (TD-027, parcial):** `PiiRedactor` sustituye por `[persona]` una racha de palabras con mayúscula que empieza por un nombre de pila hispano frecuente y contiene un apellido frecuente (`PersonNames`, listas cerradas sin dependencias). Prima la precisión: «Ruby on Rails», «San José» o un nombre de pila suelto no se tocan. Un nombre fuera de las listas no se reconoce. La decisión de fondo (un modelo local o quitar las descripciones del texto canónico) espera a medir su aporte con los 300 pares de TD-037. Cambia el *hash* del texto canónico de los perfiles con nombres: se vuelven a embeber con su siguiente cambio, y aún no hay perfiles reales.
- **Retención del registro de vistos (TD-035):** `purgeexpiredprofileviews` borra por tandas de 5 000, hasta 200 tandas por pasada, sin transacción propia: cada tanda confirma sola. Usa el índice nuevo `idx_pvl_viewed_at`, creado `CONCURRENTLY` porque la tabla ya existía. El plazo es `jobseeker.matching.suggestions.view-log-retention` y la política rechaza uno que no supere la ventana de la cuota.
- **Por qué 90 días** (decidido el 27-nov-2026 a solicitud del responsable del proyecto):
  - El mínimo técnico es la ventana de la cuota (24 h).
  - El historial sirve para reconstruir el raspado de candidatos por un reclutador falso (T-N1, riesgo R1, probabilidad y daño altos), que suele descubrirse semanas después, por una denuncia o por la revisión manual de reclutadores (ADR-0029). Un trimestre cubre ese retraso con margen.
  - Más tiempo no se justifica: cada fila asocia a un reclutador con los candidatos que vio, así que es dato personal de ambos aunque no lleve PII directa (BR-DATA-01).
  - Si una investigación abierta necesita conservar filas más allá del plazo, se exportan antes de que venzan; el plazo no se alarga para todos.

## 11. Decisiones abiertas

| ID | Pregunta | Recomendación |
|---|---|---|
| **D1** | ✅ **Resuelta (23-nov-2026): los vectores viven en tablas propias de `matching`.** Antes estaban en `candidate_profiles` y `job_postings`, pero quien los escribe es `matching`, lo que rompía que cada contexto sea dueño de sus tablas (ADR-0027); y el índice HNSW parcial exige que `discoverable` esté en la misma tabla | `profile_embeddings` y `job_embeddings` con una **copia** de `discoverable` / `published`, que mantienen `CandidateDiscoverabilityChanged` y los eventos de `job`; por defecto `false` (lado seguro). Implementado en el sub-paso 3 (migración y adaptador); `data-model.md` §4.7.1 |
| **D2** | ¿Se acepta jqwik como dependencia de pruebas? | Sí, solo en `test`, con su decisión registrada |
| **D3** | La fuente de verdad del contenido de la vacante para la representación canónica: ¿el texto de la descripción o los requisitos estructurados? | Ambos: la descripción para la afinidad semántica y los requisitos para las dimensiones, con una sola huella sobre su combinación canónica; se define con el TDD de `job` |
| **D4** | Qué hacer con un score ya publicado cuando cambia la moneda del candidato | Recalcular por el flujo normal: es un cambio de perfil como cualquier otro |
| **D5** | ✅ **Resuelta (24-nov-2026): la copia pierde su texto al anonimizar y las fotos nunca guardan texto del candidato.** `cv` borra habilidades, idiomas, autorizaciones, salario y disponibilidad (BR-DATA-05), y esta copia es donde vive el historial del reclutador: un conjunto de habilidades específicas es casi único y reidentifica junto al `account_id`, así que conservarlo la dejaría como una huella | (1) **Copia del perfil:** al recibir `profile.anonymized`, `canonical_text` y `canonical_hash` se ponen en `NULL` (restricción `CHECK`: con `anonymized_at` la fila no tiene texto); la fila se conserva con la postulación, `algorithm_version` y la fecha. (2) **Fotos del score:** guardan los puntajes, la disponibilidad de cada dimensión y la versión, y su evidencia se expresa **en términos de los requisitos de la vacante** (cuáles se cubren y en qué nivel), nunca con texto libre del candidato: el historial que el reclutador necesita es la decisión y su porqué, y eso no depende de lo que escribió la persona. Por eso las fotos no hay que anonimizarlas. (3) Lo hace un caso de uso `anonymizematchingdata` que también anula el bloque de embedding; idempotente, y correcto aunque llegue un `profile.updated` tardío porque el orden por agregado y el nivel disparado lo cubren (ADR-0016, enmienda). Criterio de aceptación de ese sub-paso: prueba de que, tras el evento, ninguna tabla de `matching` conserva texto del candidato |

## 12. No cubierto todavía

- La pantalla del «qué pasaría si» (REQ-C-01), que sigue solo en la API, y el puntaje en el listado de vacantes.
- Cuota diaria, verificación del reclutador y datos de contacto enmascarados (ADR-0025).
- La búsqueda de vacantes es de `job` (ADR-0023); `matching` solo aporta `rankjobsbyquery`, los vecinos del vector de la consulta.
- La notificación al candidato cuando un reclutador lo ve en sugeridos: ninguna regla la pide.

## 13. Pantallas del puntaje y de los sugeridos (30-nov-2026)

Thymeleaf y HTMX (ADR-0005) sobre la cadena web (ADR-0020). **No hay casos de uso nuevos:** son adaptadores de entrada de `matching` sobre `ExplainScoreUseCase` y `SuggestCandidatesForJobUseCase`, así que el control de acceso, la cuota, el registro de lo visto y las métricas son los de la API.

| Ruta | Quién | Qué muestra |
|---|---|---|
| `GET /app/jobs/{id}/score` | El candidato (BR-VIS-01) | Su porcentaje y el desglose por dimensión (BR-MATCH-02) |
| `GET /app/jobs/{id}/suggestions` | El reclutador verificado y dueño (BR-VIS-03 y 04) | Los candidatos sugeridos, enmascarados, con su desglose |

### 13.1 El puntaje del candidato

- La ficha de la vacante es de `job`, que no puede depender de `matching`: reserva un hueco que HTMX llena al cargar (`hx-get`), con un enlace de respaldo. Solo se reserva si la vacante no es propia.
- Sin la cabecera `HX-Request`, la misma ruta devuelve la página completa.
- Con HTMX **siempre responde 200** a los estados que se pueden explicar, porque la ficha no reemplaza el hueco con una respuesta de error: puntaje, «aún se está calculando», «completa tu perfil» (enlace a `/app/candidate-profile`) y, para una cuenta sin capacidad de candidato o una vacante que no es para ella, un hueco vacío. En la página completa, esos dos últimos conservan su 403 y 404.
- `updating` se avisa: el número que se ve va a cambiar (BR-MATCH-03).

### 13.2 Los sugeridos

- Se llega por un enlace desde la ficha propia **publicada**. Nunca se cargan solos: cada consulta gasta cuota de perfiles únicos y queda registrada (amenaza T-N1).
- Comparte con la API la política de límite de tasa `suggestions`, que es más estricta que la de lectura (ADR-0011).
- Muestra solo la tarjeta enmascarada (REQ-C-07): titular, país, años de experiencia, formación, hasta cinco habilidades y la disponibilidad que **este** reclutador puede ver (BR-VIS-06; `UNSET` no se pinta). Ni nombre, ni contacto, ni identificadores.
- Estados con su explicación: `PAUSED`, `PENDING_EMBEDDING`, sin candidatos, sin verificar (403), suspendida (403), cuota agotada (429), vacante no publicada (422) y ajena o inexistente (404).

### 13.3 Cómo se presenta el puntaje

- Mientras `calibrated` sea falso se dice que es **preliminar** y que no es una probabilidad (ADR-0030).
- Se muestran la afinidad semántica calibrada con su peso `α` (ADR-0017), la completitud y, por dimensión, estado, puntaje, peso y explicación. Solo una dimensión comparada tiene número. El coseno bruto no aparece.

## 14. Arnés de evaluación en CI (1-dic-2026)

NFR-EVAL-01, NFR-FAIR-01 y ADR-0017 (decisión 12 y controles C2 y C5).

### 14.1 En cada PR, sin modelo (dentro de `mvn verify`)

| Comprobación | Qué detecta |
|---|---|
| Orden de la capa estructurada sobre el conjunto dorado | Una regresión de más de 2 puntos de NDCG@10 o P@3 respecto a `evaluation/baseline.json` |
| Contrafactual de nombre y contacto | Que cambiar nombre, correo o teléfono altere el texto canónico o el puntaje. Si el texto es idéntico, ningún modelo puede distinguirlo |
| La lógica de la evaluación con un modelo falso | Que el arnés nocturno se estropee sin que nadie lo note |
| Las herramientas de `scripts/eval` (job `Evaluation harness tests`) | Errores en calibración, ranking y cobertura |

### 14.2 De noche y a mano, con el modelo real (workflow `matching-eval`)

Calcula los vectores del conjunto dorado con Ollama, informa NDCG@10 y P@3 del puntaje completo, deja un CSV para `matching_eval.py` y **falla si cambiar solo el género de las palabras** («Soy una ingeniera dedicada» frente a «Soy un ingeniero dedicado») mueve el puntaje **más de 1 punto de media**.

**C5 queda fijado:** umbral de la prueba contrafactual, diferencia media absoluta ≤ 1 punto (NFR-FAIR-01).

### 14.3 Qué no es

- El conjunto dorado es **sintético** (6 vacantes, 15 perfiles, notas puestas a mano): detecta regresiones, **no mide la precisión** ni sirve para calibrar. La cifra de la tesis exige los 300 pares reales etiquetados por dos personas (TD-037).
- La meta P@10 ≥ 0.85 no se puede evaluar aquí: con 15 perfiles por vacante y de 1 a 2 relevantes, el máximo de P@10 es 0.2. Por eso se vigila P@3.
- La prueba de nombres usa nombres de la lista de redacción; uno que no esté en ella no se redacta (TD-027).
- No se prueba la institución porque no forma parte de las señales del perfil.
- La significancia estadística (α = 0.01) de NFR-FAIR-01 se evaluará con los datos reales.

## 15. Experiencia relevante al puesto (4-dic-2026, TD-038)

**Problema.** La dimensión de experiencia (25 %) suma todos los años declarados: quien lleva diez años de contador y pide un puesto de desarrollador «cumple» los tres años que pide la vacante. Una heurística léxica (palabras del título contra las de la vacante) se descartó porque penaliza a quien escribe su trayectoria en otro idioma (doc 08 §4: el léxico retiene el 31 % del coseno entre idiomas; `qwen3` el 89 %).

**Decisión.** Cada experiencia se embebe por separado con el mismo modelo del perfil (ADR-0018) y su afinidad con la vacante pondera los años de ese periodo.

### 15.1 Qué se embebe y dónde se guarda

- **Texto:** el cargo y la descripción de una experiencia, sin fechas (las fechas no dicen nada de la relevancia), pasado por `EmbeddableText.of`, que redacta (ADR-0017, R5). Nunca el nombre de la empresa, que las señales ya no traen.
- **Tabla `experience_embeddings`** (de `matching`, sin clave foránea, como `profile_embeddings`): `candidate_profile_id`, `content_hash` (el SHA-256 del texto redactado), `embedding vector(1024)`, `embedding_model`, `computed_at`; clave primaria `(candidate_profile_id, content_hash)`. Sin índice HNSW: solo se lee por perfil. Dos experiencias con el mismo texto comparten fila.
- **Cuándo:** en el mismo trabajo de la cola que embebe el perfil (`EmbedProfileService`), **después** del vector del perfil y aunque este no haya cambiado: se borran las filas cuyo *hash* ya no está, y se embeben las que faltan o son de otro modelo, **sin transacción abierta**, una llamada por experiencia. Tope `jobseeker.matching.embedding.max-experiences` (20 por defecto, las más recientes): por encima, las demás cuentan como pendientes (§15.3).
- **Escritura condicional** a que la cuenta no esté anonimizada, como el vector del perfil. **Anonimizar** borra las filas del perfil en la misma transacción que la lápida (BR-DATA-05); apagar la capacidad o dejar de ser descubrible no las borra, igual que no borra el vector del perfil. No se exportan: son números derivados de un texto que ya se exporta.
- **Relleno:** la migración pone en la cola un trabajo `PROFILE` por cada perfil con vector, para que las experiencias existentes se embeban sin esperar a una edición.

### 15.2 Afinidad y ponderación

- **Afinidad** `aᵢ` = coseno entre el vector de la experiencia y el de la vacante, **solo con el mismo modelo**, calculado en SQL sobre los vectores guardados (`ExperienceAffinityPort`, en lote para los recalculos y los sugeridos). El puntaje sigue siendo aritmética pura: ninguna llamada al modelo al puntuar (ADR-0017, decisión 1).
- **Peso** `wᵢ = clamp((aᵢ − τ_bajo) / (τ_alto − τ_bajo), 0, 1)`: por debajo de `τ_bajo` la experiencia no cuenta; por encima de `τ_alto` cuenta entera; entre medias, en proporción. Valores **provisionales** para `qwen3-embedding:0.6b`: `τ_bajo = 0,40`, `τ_alto = 0,65`, elegidos con lo medido en el doc 08 §4.3 (coseno medio 0,33 entre pares irrelevantes y 0,73 entre relevantes). Son **por modelo**, viven con la calibración (`jobseeker.matching.scoring.calibration.experience-low` / `-high`) y entran en su *hash*, así que cambiarlos cambia `algorithm_version`.
- **Años relevantes:** la unión de los periodos, como antes, pero cada día vale el **mayor** peso entre las experiencias que lo cubren. Si todos los pesos son 1, el resultado es exactamente el total anterior.
- **Puntaje:** `min(1, relevantes / mínimo)`, como antes con el total. La explicación dice las dos cifras: «Acredita 10,0 años de experiencia, 2,5 relacionados con la vacante; la vacante pide 3: no alcanza.»

### 15.3 Casos borde

- **Experiencia sin vector** (recién editada, por encima del tope o la vacante sin vector): peso **1**, el comportamiento anterior. Nunca se castiga a alguien por la latencia del sistema; la explicación añade «afinidad pendiente en N». Cuando el vector llega, el trabajo de la cola recalcula los pares guardados del perfil (BR-MATCH-03).
- **C3 (declarar no baja el puntaje):** añadir una experiencia nunca baja los años relevantes, porque el peso de un día es el máximo de los que lo cubren. Se prueba como propiedad, igual que el resto de C3.
- **Qué pasaría si** (REQ-C-01): no añade experiencias, así que usa las afinidades guardadas tal cual.
- **Sin requisito de años** en la vacante: la dimensión sigue `NOT_APPLICABLE`; no se calculan afinidades.

### 15.4 Versión y migración

`CompatibilityAggregator.CODE_VERSION` pasa a **3**. La migración por lotes (`migratealgorithmversion`) recalcula los puntajes guardados (BR-MATCH-04); mientras las experiencias de un perfil no tienen vector, su puntaje nuevo coincide con el de la versión 2 (peso 1), y cambia cuando el relleno las embebe.

### 15.5 Validación

- **En cada PR, sin modelo:** pruebas del dominio (ponderación, unión con máximos, C3 como propiedad, pendientes) y del adaptador contra PostgreSQL 17 (afinidades por par y en lote, solo con el mismo modelo, borrado al anonimizar). El conjunto dorado sigue comparando la capa estructurada **sin** afinidades (todas pendientes), así que su línea base no cambia.
- **De noche, con el modelo real (`matching-eval`):** el conjunto dorado incluye perfiles con años de sobra **en otra área**. El arnés embebe también sus experiencias, informa NDCG@10 y P@3 con y sin ponderación, y **falla si la ponderación empeora NDCG@10 en más de 2 puntos**. Mejorarlo es el criterio de cierre de esta parte de TD-038; hasta que esa ejecución lo confirme, la ponderación se publica dentro del puntaje preliminar (ADR-0030).
- **Calibración:** los `τ` se reajustan por modelo con el protocolo de 300 pares (TD-037), igual que Platt. No se inventan a partir de etiquetas sintéticas.

## 16. Sugerencia del vínculo de una pregunta (8-dic-2026, BR-APPQ-04)

`job` pide, por `QuestionFieldSuggestionPort`, los campos del perfil parecidos al texto de una pregunta de postulación. `matching` lo responde con `suggestprofilefields`: compara el vector de la pregunta con los de unas descripciones fijas de cada campo y devuelve hasta 3 por encima de un umbral. No lee ni escribe la base. El diseño y lo construido están en `tdd/job-module.md` §10.9 (sub-paso 5); el umbral es provisional (TD-064).

## 17. Recuperación con filtros restrictivos (12-dic-2026, TD-082)

La recuperación de sugeridos ya fija `hnsw.iterative_scan = relaxed_order` y `ef_search` no menor que la página, local a la transacción (TD-012, TD-R68). TD-082 pedía medir su *recall* con **filtros restrictivos** antes de que ADR-0035 añada exclusiones por empresa y por reclutador. Resultado (informe `11-medicion-recuperacion-vectorial...` §2.5, 30.000 perfiles, 90 % y 98 % filtrados): con la regla la página sale **siempre completa** y el recall es 0,89 a 1,00; sin ella queda en 0,02 a 0,93 con páginas cortas. Parámetros elegidos: `relaxed_order`, `ef_search` configurable (100 por omisión) y `hnsw.max_scan_tuples` en el valor de pgvector (20.000), a revisar con más de ~100.000 perfiles. Los filtros nuevos **van dentro** de la consulta de recuperación, no después del *top-K*.

Orden con tres estados (12-dic-2026, ADR-0030 enmienda 1): primero la lista principal ordenada por puntaje con la tolerancia solo para `ACTIVELY_LOOKING`; `OPEN` va detrás a puntaje similar; `UNAVAILABLE` aparece al final, con su puntaje y marcado «No disponible», sin ocultarse ni alterar nada (`SuggestionRanking`, prueba `anUnavailableCandidateComesLastEvenWithTheHighestScore`).

**Repetición con la exclusión real (14-dic-2026).** La misma consulta de producción, con las cuentas que la elegibilidad de contacto excluye, sobre 30 000 perfiles del modelo vigente (20 % no descubribles), 30 consultas por fila, VM de desarrollo de 3 núcleos (`RetrievalRecallMeasurementTest.measureWithExclusions`):

| Excluidas | Página | *Recall* medio | p50 ms | p95 ms |
|---|---|---|---|---|
| 0 % | 50 / 200 | 0,997 / 0,998 | 57 / 62 | 80 / 437 |
| 1 % | 50 / 200 | 0,997 / 0,998 | 51 / 63 | 128 / 81 |
| 50 % | 50 / 200 | 0,999 / 0,995 | 102 / 136 | 163 / 196 |
| 90 % | 50 / 200 | 0,943 / 0,934 | 197 / 333 | 245 / 449 |
| 98 % | 50 / 200 | 0,938 / 0,988 | 428 / 1 348 | 561 / 1 691 |

La página sale siempre completa. Calcular el conjunto excluido cuesta poco: con 10 000 perfiles, las cuatro consultas de `cv` tardan cada una unos 23 ms de mediana y menos de 40 ms de p95, incluida la apertura de la conexión (`ContactRestrictionsMeasurementTest`, 500 a 1 000 cuentas por consulta). Límites: corpus sintético, máquina compartida y sin concurrencia; la carga de 100 personas con exclusiones se repite en el servidor real (TD-063).

## 18. Elegibilidad de contacto (13-dic-2026, ADR-0035 §2 y §5)

`ContactRestrictions` reúne a quién no puede ver ni escribir un reclutador. La respuesta es un conjunto de cuentas: nadie sabe por qué regla se ocultó a alguien, y no se publica ningún total.

| Regla | Quién la conoce | Vale con la bandera apagada |
|---|---|---|
| El reclutador excluyó al candidato (D6) | `cv` | Sí (el canal para excluir exige la bandera) |
| El candidato excluyó a la empresa (D5) | `cv` | Sí (ídem) |
| El candidato excluyó la cuenta del reclutador (D63) | `cv` | No: antes solo ocultaba la disponibilidad |
| El candidato trabaja en la empresa o en su cliente (D3, D19) | `cv` | No |
| Un colega de la empresa tiene un proceso activo (D11) | `ats`, con las vacantes que da `job` | No |
| Ya tuvo un proceso en esa vacante (D12), solo en sugeridos | `ats` | No |

- **Dependencias.** `matching` declara `CompanyProcessPort` y lo implementa un adaptador de entrada de `ats`, porque `matching` no puede depender de él.
- **Dentro de la consulta.** Las cuentas restringidas se filtran en la consulta de vecinos (`NEAREST_PROFILES_SQL`), así la lista no sale más corta por ellas. Se comparan contra un arreglo calculado una vez y no con un `not exists`, para no sacar al plan del índice HNSW. Con el 97 % de las cuentas excluidas la página sigue completa (`JdbcEmbeddingRetrievalRecallTest`).
- **Haberlo visto no basta.** `resolvesuggestedcandidate` (solicitud de contacto e invitación directa) vuelve a preguntar y responde `404`.
- **Recontacto (BR-VIS-09 a 11).** Con la bandera encendida, a quien ya se conoce se le puede invitar aunque no sea descubrible ni esté buscando (D7, D8); las exclusiones y los procesos de colegas siguen mandando. Apagada, sigue pidiendo descubrible y «buscando activamente».
- **Alcance de D11.** Solo restringe lo que inician los demás reclutadores (D57): el candidato puede postular a otra vacante de la empresa, y las postulaciones existentes no cambian (D56).
- **Pendiente.** El historial de procesos terminados con sus notas internas (D12) se construye con la vista con identidad, que es donde se muestra.

## 19. Sugeridos con identidad (13-dic-2026, ADR-0035 §1, BR-DISC-01)

- **De dónde sale.** `matching` sigue devolviendo identificadores opacos. `SuggestedIdentities`, en el adaptador de entrada, pide a `cv` (`GetCandidateIdentitiesUseCase`) la identidad de **los que se van a mostrar**; no se guarda ni se registra.
- **Qué incluye.** Nombre, titular, biografía, puestos (cargo, empresa, fechas) y formación. No incluye foto, correo, teléfono, enlaces ni la cuenta; las descripciones de los puestos tampoco salen. En el texto libre se quitan los datos de contacto (`PiiRedactor.redactContacts`), conservando los nombres.
- **Quién no sale.** Quien no es descubrible según `cv` o está anonimizado queda como tarjeta enmascarada o fuera.
- **Dónde.** La API añade `identity` (ausente con la bandera apagada, así la respuesta no cambia) y la pantalla muestra el nombre y «Ver el perfil».
- **Antes de encender la bandera** faltan la elección de visibilidad al crear el perfil y el texto de la política de privacidad (TD-052), condiciones del ADR-0035. La alerta por patrones de consulta atípicos (§11 del ADR) no está construida; hoy actúan la verificación, la cuota de perfiles únicos, el registro de vistos y el límite de peticiones.

## 20. Puestos simultáneos en la experiencia (ADR-0035 D53, D54, D64), 13-dic-2026

Amplía el §15. `CODE_VERSION` pasa a **4**: los puntajes guardados se recalculan.

- Cada tramo en que coinciden varias experiencias vale la suma del **grupo de mayor peso en que todas están relacionadas entre sí**. Una sola experiencia es un grupo, así que sin relaciones es el máximo de siempre; una cadena de parecidos no suma dos roles distintos y declarar una experiencia más nunca baja el puntaje (control C3).
- «Relacionadas» es coseno entre sus *embeddings* (`experience_embeddings`, mismo modelo) **≥ 0,75**, provisional y por modelo (`experience-related`, parte del *hash* de calibración). Sin coseno, o con la vacante sin vector, se tratan como distintas. El mismo texto es el mismo rol.
- El desglose dice cuando hubo suma y lista los puestos simultáneos distintos con su tiempo; el cargo va redactado.
- La tarjeta del sugerido y la elegibilidad siguen con el tiempo de calendario.
- El umbral 0,75 **no está medido** con un modelo real: se ajusta con los pares etiquetados (TD-037).
