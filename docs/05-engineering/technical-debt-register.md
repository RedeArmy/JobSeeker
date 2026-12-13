# Registro de Deuda Técnica
## Sistema Inteligente de Análisis de Compatibilidad CV-Vacante con CRM de Postulaciones

| Campo | Valor |
|---|---|
| **Estado** | 🟡 En revisión |
| **Versión** | 1.60 — se registra TD-092 (jornada y relación del puesto), 12-dic-2026; antes 1.59 — se paga TD-082 (TD-R90); antes 1.58 — TD-082 sube a S2 por la revisión de los ADR (11-dic-2026); antes 1.57 — se registra TD-091 (cifrado de los mensajes), 11-dic-2026; antes 1.56 — se registra TD-090 (fuente Unicode en los PDF), 11-dic-2026; antes 1.55 — se pagan TD-087 (TD-R88) y TD-089 (TD-R89, reversión del retiro de un perfil), 11-dic-2026; antes 1.54 — se registra TD-087 y se paga TD-088 (TD-R87), cierre de la Ola 2, 10-dic-2026; antes 1.53 — se pagan TD-075, TD-076 y TD-080 (TD-R84 a TD-R86): una sola recarga de banderas, índices en las claves foráneas y retención de entregas de correo |
| **Fecha** | 9 de diciembre de 2026 |
| **Dueño del documento** | Responsable del proyecto |
| **Revisión del registro** | Al cerrar cada sprint y antes de cada hito de la hoja de ruta |
| **Documentos relacionados** | `docs/05-engineering/definition-of-done.md`, `docs/05-engineering/test-strategy.md`, `docs/05-engineering/coding-standards.md`, `docs/01-product/roadmap-and-release-plan.md` |

---

## 1. Propósito

Llevar en un solo lugar la deuda técnica **conocida**: qué es, qué evidencia la sostiene, cuánto cuesta no pagarla, cuándo se vuelve urgente y si ya se arregló. Una deuda que no está escrita no se puede priorizar ni cerrar, y una que se cerró sin evidencia vuelve a aparecer.

Este registro **no** reemplaza a los ADR (que fijan decisiones) ni a las notas de PR (que explican un cambio): los enlaza. Tampoco es una lista de deseos; solo entra lo que ya cuesta o costará, con un disparador concreto.

## 2. Cómo se usa

1. **Alta.** Es el criterio #17 de `docs/05-engineering/definition-of-done.md`: toda PR deja registrada o paga la deuda que origina o descubre. Quien detecta deuda (revisión de PR, hallazgo de Sonar o de CI, auditoría, intermitencia de una prueba) abre una ficha con la plantilla de §9 en la misma PR o en la siguiente. Una deuda que se paga en la misma PR que la origina no necesita ficha.
2. **Clasificación.** Cada ficha lleva tipo, severidad, esfuerzo, confianza, interés y **disparador**: el hito o la fecha a partir de los cuales deja de ser aceptable. La severidad se fija por impacto, no por lo incómoda que sea de arreglar.
3. **Revisión.** Al cerrar cada sprint se repasa el tablero de §4: nada de severidad S2 puede pasar su disparador abierto, y las fichas sin movimiento durante tres sprints se revalidan o se descartan.
4. **Pago.** Cada PR que toca un área con deuda abierta de esfuerzo XS en esa área la paga. Cada sprint reserva al menos una partida para deuda S2 o S3.
5. **Cierre.** Una ficha se pasa a §6 solo con **evidencia**: PR, prueba que falla sin el arreglo y, si procede, métrica. «Resuelta» sin criterio de cierre cumplido se reabre.
6. **Aceptación.** Aceptar deuda es una decisión con motivo, dueño y **fecha de vencimiento**; al vencer se revisa. Las aceptadas viven en §7.

## 3. Clasificación

**Severidad** (impacto si no se paga)

| Nivel | Nombre | Criterio | Plazo |
|---|---|---|---|
| S1 | Crítica | Pérdida o exposición de datos, o servicio caído | Antes de fusionar o desplegar |
| S2 | Alta | Bloquea o degrada un hito próximo, o riesgo de privacidad o seguridad no explotable hoy | Antes de su disparador |
| S3 | Media | Coste recurrente de mantenimiento o rendimiento | En 3 sprints o al tocar el área |
| S4 | Baja | Mejora oportunista | Cuando convenga |

**Esfuerzo:** **XS** < 2 horas; **S** < 1 día; **M** 1 a 3 días; **L** 1 a 2 semanas; **XL** > 2 semanas.

**Confianza** (cómo se sabe): **Medida** (se midió o se contó con una herramienta), **Leída** (se deduce del código sin ejecutarlo), **Hipótesis** (se infiere de la documentación o del diseño y hay que validarla).

**Estado:** Abierta · Planificada (tiene sprint o ADR asignado) · En curso · Resuelta · Aceptada · Descartada.

## 4. Tablero

Corte: 9-dic-2026.

| Severidad | Abiertas o planificadas |
|---|---|
| S1 Crítica | 0 |
| S2 Alta | 6 |
| S3 Media | 9 |
| S4 Baja | 9 |
| **Total** | **24** |

- **Abiertas:** 17 · **Planificadas:** 7 · **Resueltas:** 90 · **Aceptadas:** 7.
- **S2 abiertas con disparador próximo** (decidir el siguiente sprint): TD-005 y TD-016 (primer despliegue), más TD-020 (antes de usuarios reales) y TD-066 (antes de crear el proyecto de Supabase).
- **Métricas a seguir en cada revisión:** deuda abierta por severidad, edad de las S2 en días, número de cierres por sprint, aceptadas vencidas.

## 5. Registro de deuda abierta

| ID | Título | Tipo | Sev | Esf | Confianza | Estado | Disparador |
|---|---|---|---|---|---|---|---|
| TD-005 | Dimensionamiento de producción sin definir | Operación | S2 | S | Hipótesis | Abierta | Antes del primer despliegue (ADR-0026) |
| TD-016 | Documentación y entrega sin cerrar | Documentación | S2 | L | Medida | Abierta | Antes del primer despliegue |
| TD-022 | Calibración y cobertura de ESCO sin datos reales; arnés fuera de CI | Pruebas | S3 | L | Medida | Abierta | Antes de fijar el modelo de embeddings (ADR-0018) |
| TD-027 | Nombres fuera de las listas y decisión sobre las descripciones (los nombres frecuentes ya se redactan, TD-R47) | Privacidad | S4 | M | Medida | Abierta | Protocolo de 300 pares (TD-037) |
| TD-029 | La latencia de `embedentity` no está medida: la VM de desarrollo no expone AVX2 | Operación | S3 | S | Leída | Abierta | Hardware con AVX2 disponible (ADR-0026); el instrumento ya existe |
| TD-048 | El pipeline ordena en memoria con un tope de 1 000 postulaciones por vacante | Rendimiento | S4 | M | Leída | Abierta | Una vacante con más de 1 000 postulaciones, o el pipeline medido por encima de 1 s |
| TD-052 | Textos legales sin revisar: la aceptación está construida pero no se exige | Cumplimiento | S2 | S | Leída | Planificada | Revisión legal de `docs/06-operational/`; antes de usuarios reales |
| TD-057 | La Secret Key de borrado no está creada en ningún entorno real | Operación | S2 | S | Leída | Planificada | Al crear *staging* y producción (ADR-0026) |
| TD-058 | La parte semántica de la búsqueda no está calibrada ni medida con Ollama | Rendimiento | S3 | M | Leída | Abierta | Hardware con AVX2 y el protocolo de 300 pares |
| TD-059 | Sin rebotes ni quejas del correo: se sigue escribiendo a direcciones que fallan | Operación | S3 | M | Leída | Abierta | Con tráfico real de correo, o al subir de plan |
| TD-060 | Los correos son texto plano; el HTML con plantilla espera a la nueva interfaz | Producto | S4 | S | Leída | Planificada | Refactorización de las páginas (después de la Ola 3) |
| TD-063 | NFR-SCAL-01 (100 personas a la vez) sin verificar fuera de la VM de desarrollo | Rendimiento | S3 | S | Medida | Abierta | El servidor real (ADR-0026) |
| TD-064 | El umbral y las descripciones de la sugerencia del vínculo de una pregunta no están calibrados | Calidad | S3 | S | Leída | Abierta | Hardware con AVX2 y un conjunto de preguntas etiquetadas |
| TD-065 | La validación de tokens de Clavaris usa `RestTemplate`, marcado para eliminación en Spring Framework 7 | Plataforma | S4 | M | Leída | Abierta | Que Spring Security acepte un `RestClient` en `NimbusJwtDecoder`, o el aviso de la próxima versión mayor de Spring Framework |
| TD-066 | Sin RLS ni revocación de permisos sobre las tablas: la API de datos de Supabase podría exponerlas | Seguridad | S2 | M | Hipótesis | Abierta | Antes de crear el proyecto de Supabase de *staging* (ADR-0026) |
| TD-077 | Clases demasiado grandes: un repositorio de 679 líneas, un controlador de 617 y configuraciones de 500 a 580 | Mantenibilidad | S4 | M | Medida | Abierta | Al tocar esas clases en la siguiente ola |
| TD-078 | Cincuenta y nueve páginas HTML completas repiten cabecera y CSRF; faltan puntos de referencia de accesibilidad y confirmaciones | Producto | S4 | M | Medida | Planificada | Refactorización de las páginas (después de la Ola 3, TD-060) |
| TD-081 | El reclamo de la bandeja es proporcional a la cola pendiente y toma un bloqueo global | Rendimiento | S4 | M | Hipótesis | Abierta | Una ráfaga que deje más de unos miles de eventos pendientes |
| TD-091 | Los mensajes de la mensajería directa no se cifran a nivel de aplicación (solo RLS y el cifrado en reposo del proveedor) | Seguridad | S3 | M | Hipótesis | Abierta | Que la revisión legal (TD-052) o una auditoría lo pida, o antes de abrir la función a usuarios reales |
| TD-092 | El puesto no declara jornada ni relación (D50) y las experiencias anteriores al enlace no se enlazan hasta el siguiente evento de empresa | Producto | S4 | M | Leída | Abierta | Antes de encender `talent-discovery-identity`, o la revisión visual de la Ola 3 |
| TD-090 | Los CV en PDF usan la fuente estándar (Helvetica): un carácter fuera de Latin-1 se sustituye | Calidad | S4 | S | Leída | Abierta | Una persona o una marca que necesite alfabeto no latino, o la revisión visual de la Ola 3 |
| TD-083 | Imagen sin firma ni atestación de procedencia (no hay registro de imágenes) | Seguridad | S3 | M | Leída | Planificada | Al elegir el registro de imágenes (ADR-0026) |
| TD-037 | El puntaje se publica sin calibrar: `α`, pesos y Platt son valores iniciales | Calidad | S2 | M | Leída | Planificada | Pares etiquetados reales (protocolo de 300 pares); las herramientas ya existen |
| TD-038 | El puntaje compara habilidades por texto y alias, no por concepto de la taxonomía | Dominio | S3 | M | Leída | Planificada | Calibración de TD-037 (umbrales del escalón de embeddings) |
| TD-049 | Fin de soporte de Spring Boot 4.2 (31-dic-2027) | Plataforma | S3 | L | Medida | Planificada | 2027-09-30 (inicio de la subida) |

### Fichas

#### TD-005 — Dimensionamiento de producción sin definir

**Operación** · **S2 Alta** · esfuerzo **S** · confianza **Hipótesis** · **Abierta**

- **Evidencia:** Sin configuración de pool de conexiones, hilos de Tomcat, hilos virtuales ni banderas de JVM más allá de `MaxRAMPercentage=75`. El agrupador de Supabase impone el límite real.
- **Interés (qué cuesta no pagarla):** Con valores por defecto (pool de 10, 200 hilos) las peticiones esperan conexión bajo carga moderada.
- **Disparador:** Antes del primer despliegue (ADR-0026).
- **Remediación propuesta:** Fijar `maximum-pool-size`, `connection-timeout` y `max-lifetime` según el límite del agrupador; decidir `spring.threads.virtual.enabled`; añadir `-XX:+ExitOnOutOfMemoryError`. Documentar en ADR-0026.
- **Criterio de cierre:** Valores en `application-prod.yml` con su razón y una prueba de carga básica sin saturar el pool a la concurrencia objetivo. El instrumento ya existe (`load-testing/`, `load-testing.md`).
- **Referencias:** `docs/03-architecture/adr/0026-deployment-topology-and-disaster-recovery.md`

#### TD-016 — Documentación y entrega sin cerrar

**Documentación** · **S2 Alta** · esfuerzo **L** · confianza **Medida** · **Abierta**

- **Evidencia:** 40 documentos «En revisión» (27 fuera de la revisión de arquitectura de noviembre; recontado el 27-nov-2026); ADR-0021 aprobado (26-nov-2026) y 0022 a 0025 sin escribir; ADR-0026 sin aprobar (bloqueado por datos del responsable); `cd-staging.yml` es un marcador inerte.
- **Interés (qué cuesta no pagarla):** Sin ADR de almacenamiento de archivos, notificaciones, búsqueda, organizaciones e IA responsable no se pueden construir esas funciones; sin despliegue no hay validación real.
- **Disparador:** Antes del primer despliegue.
- **Remediación propuesta:** Escribir y aprobar los ADR pendientes, resolver el bloqueo de ADR-0026 y activar el CD.
- **Criterio de cierre:** Los cinco ADR escritos y el 0026 aprobado; CD ejecutando contra staging.
- **Referencias:** `docs/03-architecture/adr/0026-deployment-topology-and-disaster-recovery.md`

#### TD-022 — Calibración y cobertura de ESCO sin datos reales; arnés fuera de CI

**Pruebas** · **S3 Media** · esfuerzo **L** · confianza **Medida** · **Abierta**

- **Evidencia:** El arnés de `scripts/eval` está construido pero no se ha corrido con datos reales; faltan unos 30 CV y ofertas anonimizados y una cohorte etiquetada. Las pruebas del arnés en Python no corren en CI.
- **Interés (qué cuesta no pagarla):** El modelo de embeddings sigue provisional y la métrica de precisión (≥ 0,85) no se puede demostrar.
- **Disparador:** Antes de fijar el modelo de embeddings (ADR-0018).
- **Remediación propuesta:** Conseguir los datos con consentimiento, correr la medición y conectar las pruebas del arnés a CI.
- **Criterio de cierre:** Informe de cobertura y calibración archivado y pruebas del arnés en CI.
- **Referencias:** `docs/03-architecture/adr/0018-embedding-model-selection-and-versioning.md`

#### TD-027 — Nombres fuera de las listas y decisión sobre las descripciones

**Privacidad** · **S4 Baja** · esfuerzo **M** · confianza **Medida** · **Abierta**

- **Evidencia:** Desde el 27-nov-2026 (TD-R47), `PiiRedactor` redacta los nombres de persona hispanos frecuentes con listas cerradas (`PersonNames`). Un nombre fuera de las listas, por ejemplo uno maya como «Ixchel Tzunun», sigue llegando al servicio de embeddings, y una prueba lo fija.
- **Interés (qué cuesta no pagarla):** Bajo: el servicio de embeddings es Ollama local por defecto (ADR-0004), así que el texto no sale del entorno propio. Sube si algún caso usa la API externa.
- **Disparador:** Protocolo de 300 pares (TD-037), que permite medir si las descripciones aportan al puntaje.
- **Remediación propuesta:** Con la medición, excluir las descripciones del texto canónico si no aportan; si aportan, reconocimiento de entidades con un modelo local, o ampliar las listas con nombres de la cohorte.
- **Criterio de cierre:** Decisión registrada con la medición del aporte de las descripciones, y prueba de nombres si se mantienen.
- **Referencias:** `docs/03-architecture/adr/0017-matching-v2-pipeline-calibration-and-freshness.md`; `tdd/matching-module.md` §10.6
#### TD-029 — La latencia de `embedentity` no está medida: la VM de desarrollo no expone AVX2

**Operación** · **S3 Media** · esfuerzo **S** · confianza **Leída** · **Abierta**

- **Evidencia:** El contrato del cliente ya se validó contra un Ollama real (TD-R25) y el instrumento de medición existe y está probado (`scripts/eval/embedding_latency.py`, TD-R28), pero esta VM oculta AVX/AVX2 (verificado de nuevo el 25-nov-2026): `llama.cpp` corre con SSE y un embedding de ~25 tokens tarda de 4 a 25 s. Un perfil de ~400 tokens son ~80 s más 30 s de ventana: ~110 s, al límite del objetivo de 120 s.
- **Interés (qué cuesta no pagarla):** El objetivo de frescura p95 ≤ 120 s está instrumentado y su contrato validado, pero no demostrado; y si ADR-0026 elige un huésped que oculta AVX2, el embedding será unas cien veces más lento sin que nada lo avise.
- **Disparador:** Hardware con AVX2 disponible (ADR-0026).
- **Remediación propuesta:** Ejecutar `python3 -I scripts/eval/embedding_latency.py --repeats 20 --out latencia.json` en ese hardware (se niega a medir sin AVX2), archivar la tabla en el doc 08 §8 y comprobar con `--num-thread` si fijarlo por debajo de la cuota de CPU estabiliza los tiempos. Procedimiento en `11-medicion-recuperacion-vectorial-y-latencia-de-embeddings.md` §3.3.
- **Criterio de cierre:** Una medición archivada en hardware con AVX2 con el modelo vigente, y el p95 observado frente al objetivo.
- **Referencias:** `docs/03-architecture/architecture-review-2026-11/08-medicion-ollama-y-bakeoff-embeddings.md` §8; `11-medicion-recuperacion-vectorial-y-latencia-de-embeddings.md`

#### TD-048 — El pipeline ordena en memoria con un tope de 1 000 postulaciones por vacante

**Rendimiento** · **S4 Baja** · esfuerzo **M** · confianza **Leída** · **Abierta**

- **Evidencia:** `ListJobApplicationsService` lee hasta 1 000 postulaciones de la vacante, pide sus puntajes a `matching` en un lote y ordena en memoria (regla 6 y D4 del TDD de `ats`). Por encima del tope solo ordena las primeras y responde `truncated: true`.
- **Interés (qué cuesta no pagarla):** Una vacante con más postulaciones no mostraría a todas en el orden correcto, y el costo de cada lectura crece con el número de postulaciones.
- **Disparador:** Una vacante con más de 1 000 postulaciones (la métrica `jobseeker_usecase_total{use_case="list_job_applications",outcome="truncated"}` lo delata), o el pipeline medido por encima de 1 s.
- **Remediación propuesta:** Una proyección del puntaje en `ats`, alimentada por un evento de `matching`, para ordenar y paginar en SQL (D4).
- **Criterio de cierre:** El pipeline ordena y pagina en la base con cualquier número de postulaciones, probado con más de 1 000.
- **Referencias:** `docs/03-architecture/tdd/ats-tracker-modules.md` §6 (regla 6), §10.2 y D4

#### TD-052 — Textos legales sin revisar: la aceptación está construida pero no se exige

**Cumplimiento** · **S2 Alta** · esfuerzo **S** · confianza **Leída** · **Planificada**

- **Evidencia:** el mecanismo existe desde el 29-nov-2026 (`tdd/account-lifecycle.md` §9): versiones y URL por configuración, registro en `legal_acceptances` y bloqueo hasta aceptar en la web y la API. Pero los textos de `docs/06-operational/` siguen siendo borradores sin revisión legal (🔴), así que no hay versión que configurar y no se exige nada.
- **Interés (qué cuesta no pagarla):** sin aceptación registrada no hay base para tratar los datos de usuarios reales.
- **Disparador:** la revisión legal de los textos, antes de tener usuarios reales. La política de privacidad debe decir además que el perfil de un reclutador (nombre, foto, experiencia y formación) se muestra a quien consulta una de sus vacantes publicadas (BR-ACCT-08): hasta entonces la bandera `recruiter-public-profile` queda apagada.
- **Remediación propuesta:** publicar los textos revisados y configurar `LEGAL_TERMS_VERSION`/`_URL` y `LEGAL_PRIVACY_VERSION`/`_URL` en cada entorno. No hace falta cambiar código.
- **Criterio de cierre:** textos revisados publicados y sus versiones configuradas en producción.
- **Referencias:** `docs/06-operational/`, `docs/03-architecture/tdd/account-lifecycle.md` §9

#### TD-063 — NFR-SCAL-01 sin verificar fuera de la VM de desarrollo

**Rendimiento** · **S3 Media** · esfuerzo **S** · confianza **Medida** · **Abierta**

- **Evidencia:** en la VM de desarrollo (3 núcleos compartidos con el generador de carga), tras TD-R68, 100 personas cumplen todos los objetivos con poca holgura de CPU; antes, los sugeridos y la búsqueda los pasaban (`load-testing.md` §4). Una VM compartida no prueba la capacidad del servidor real.
- **Interés (qué cuesta no pagarla):** no se sabe si el servidor elegido aguanta a la cohorte de validación sin degradación perceptible.
- **Disparador:** el servidor real (ADR-0026), antes de abrirlo a la cohorte.
- **Remediación propuesta:** repetir `load-testing/` en el servidor con el generador en otra máquina; ajustar el dimensionamiento con TD-005.
- **Criterio de cierre:** una ejecución a 100 personas en el servidor real que cumple los umbrales, registrada en `load-testing.md` con su fecha y su máquina.
- **Referencias:** `docs/05-engineering/load-testing.md`, NFR-SCAL-01, TD-005

#### TD-064 — La sugerencia del vínculo de una pregunta no está calibrada

**Calidad** · **S3 Media** · esfuerzo **S** · confianza **Leída** · **Abierta**

- **Evidencia:** `jobseeker.matching.question-link.min-similarity` vale 0,45, el mismo valor inicial que la búsqueda, y las descripciones de `matching-module/src/main/resources/question-link/profile-fields.tsv` se escribieron sin medir (TDD de job §10.9, sub-paso 5). Las pruebas usan un modelo falso: comprueban el camino, no la calidad de lo sugerido.
- **Interés (qué cuesta no pagarla):** con un umbral alto no se sugiere nada; con uno bajo se sugieren campos que no corresponden. El reclutador siempre confirma (BR-APPQ-04), así que el riesgo es de utilidad, no de datos mal vinculados.
- **Disparador:** hardware con AVX2 (TD-029) para correr el modelo real, antes de encender la bandera `application-questions` para todos.
- **Remediación propuesta:** etiquetar unas 100 preguntas reales o de la bolsa estándar con su campo (o ninguno), medir con el modelo vigente de ADR-0018 la precisión del primer sugerido y la tasa de «ninguno» a varios umbrales, y ajustar el umbral y las descripciones.
- **Criterio de cierre:** el umbral elegido y su medición registrados en el TDD de `job` §10.9, con el modelo y la fecha.
- **Referencias:** BR-APPQ-04, `docs/03-architecture/tdd/job-module.md` §10.9, ADR-0018, TD-029

#### TD-065 — La validación de tokens usa `RestTemplate`, marcado para eliminación

**Plataforma** · **S4 Baja** · esfuerzo **M** · confianza **Leída** · **Abierta**

- **Evidencia:** SonarCloud (regla `java:S5738`) marca `ClavarisJwtDecoder.decoderFor` (`app/.../security/api/`): `NimbusJwtDecoder.withJwkSetUri(...).restOperations(new RestTemplate(factory))`. En Spring Security 7.2 ese constructor solo acepta `RestOperations`, así que hoy no hay alternativa con `RestClient`; la única salida es construir el decodificador con `withJwkSource` y el recuperador de recursos de Nimbus (`DefaultResourceRetriever`, con sus tiempos de espera).
- **Interés (qué cuesta no pagarla):** ninguno mientras `RestTemplate` exista: el aviso no cambia el comportamiento. Si una versión mayor de Spring Framework lo elimina, la subida se rompe en la cadena de seguridad de la API (ADR-0020) y no en un lugar cualquiera.
- **Disparador:** que Spring Security ofrezca `restClient(...)` en el constructor del decodificador (el cambio sería de una línea), o el aviso de eliminación de la próxima versión mayor de Spring Framework, lo que ocurra primero. TD-049 (subida de Spring Boot) debe revisarlo.
- **Remediación propuesta:** esperar al cambio de Spring Security; si no llega antes de TD-049, pasar a `withJwkSource` con un `JWKSource` de Nimbus que conserve los tiempos de espera obligatorios (ADR-0020, regla 12), la caché del conjunto de claves y la validación de `aud`.
- **Criterio de cierre:** `ClavarisJwtDecoder` sin `RestTemplate`, con las pruebas de ADR-0020 (JWKS colgado, rotación de claves, `aud`) en verde y SonarCloud sin la incidencia.
- **Referencias:** ADR-0020, TD-049

#### TD-066 — Sin RLS ni revocación de permisos: la API de datos de Supabase podría exponer las tablas

**Seguridad** · **S2 Alta** · esfuerzo **M** · confianza **Hipótesis** · **Abierta**

- **Evidencia:** las 53 migraciones crean 58 tablas en el esquema por defecto (`public`) y ninguna habilita *row level security* ni revoca permisos a los roles `anon` y `authenticated`; una búsqueda de `RLS`, `PostgREST` y `anon key` en migraciones y documentos no da ningún resultado. El perfil `prod` se conecta con credenciales directas de Postgres, así que la aplicación no depende de esos roles. Lo que no se verificó es qué permisos concede por defecto un proyecto real de Supabase (el spike R13 nunca usó uno, ver `application-prod.yml`).
- **Interés (qué cuesta no pagarla):** si la API de datos de Supabase está activa y esos roles heredan permisos sobre las tablas, quien tenga la clave pública del proyecto podría leer o escribir datos personales (cuentas, contactos, perfiles, postulaciones) sin pasar por ninguna regla de la aplicación. Es la clase de fallo que no deja rastro en los registros de la aplicación.
- **Disparador:** antes de crear el proyecto de Supabase de *staging* (ADR-0026).
- **Avance (9-dic-2026):** los pasos 2 y 3 están hechos: la migración `V20261209100000__app_enable_rls_and_revoke_api_roles` activa la RLS en todas las tablas y revoca todo a `anon` y `authenticated` (también por defecto para lo que se cree después), `MigrationsIntegrationTest` falla si una tabla nueva no activa su RLS y `SupabaseRolesMigrationTest` reproduce los roles de Supabase con sus permisos por defecto y comprueba que quedan sin ninguno. Condición: la aplicación y Flyway deben conectarse con el mismo rol, el dueño de las tablas. Faltan los pasos 1 y 4, que dependen del proyecto real.
- **Remediación propuesta:** (1) desactivar la API de datos del proyecto, que la aplicación no usa; (2) una migración que ejecute `alter table … enable row level security` en todas las tablas, sin políticas, y `revoke all … from anon, authenticated` más `alter default privileges … revoke`; (3) una prueba en el CI que falle si una migración nueva crea una tabla sin esas dos líneas; (4) comprobar el resultado contra el proyecto real con `has_table_privilege('anon', …)`.
- **Criterio de cierre:** la consulta de permisos de `anon` y `authenticated` sobre todas las tablas devuelve falso en *staging*, y la prueba del CI protege las tablas nuevas.
- **Referencias:** ADR-0026, ADR-0027, `docs/04-security/security-audit-2026-12.md` §4



#### TD-077 — Clases demasiado grandes

**Mantenibilidad** · **S4 Baja** · esfuerzo **M** · confianza **Medida** · **Abierta**

- **Evidencia:** `JdbcEmbeddingRepository` (679 líneas, 8 consultas de lista), `JobManagementScreenController` (617), `JobConfiguration` (583), `AuthConfiguration` (564), `CvConfiguration` (558) y `AtsConfiguration` (519). Solo 5 métodos pasan de 60 líneas (el mayor, `NoticeTexts.build`, 83), así que el problema es la agrupación y no la complejidad de los métodos.
- **Interés (qué cuesta no pagarla):** cada cambio toca un archivo que todos los casos de uso comparten, con conflictos de fusión y revisiones largas.
- **Disparador:** al tocar esas clases en la siguiente ola.
- **Remediación propuesta:** partir el repositorio de embeddings por consulta (vectorial, cola y mantenimiento) y cada `*Configuration` por grupo de casos de uso, sin cambiar el comportamiento; el controlador de gestión de vacantes, por pantalla.
- **Criterio de cierre:** ninguna clase de producción pasa de 400 líneas sin una nota que lo justifique.
- **Referencias:** `docs/05-engineering/coding-standards.md`

#### TD-078 — Cincuenta y nueve páginas HTML completas repiten cabecera y CSRF; faltan puntos de referencia de accesibilidad y confirmaciones

**Producto** · **S4 Baja** · esfuerzo **M** · confianza **Medida** · **Planificada**

- **Evidencia:** las 59 plantillas son documentos HTML completos y solo 5 usan fragmentos compartidos; cada una declara su propia cabecera y 13 repiten la `<meta name="_csrf">`. Hay 53 con `<main>` pero solo 3 con `<nav>`, ninguna con `<header>` ni un enlace para saltar al contenido, y la hoja de estilos mide 2,8 KB. En `job/manage.html` hay 6 `hx-delete` sin ningún `hx-confirm`, mientras que el perfil y la visibilidad sí lo piden. No hay estilos ni controladores de eventos en línea: la CSP estricta se cumple.
- **Interés (qué cuesta no pagarla):** un cambio de cabecera exige editar 59 archivos; la navegación con teclado y lectores de pantalla es pobre; y una pulsación accidental borra un requisito, una regla o una pregunta del borrador sin avisar.
- **Disparador:** la refactorización de las páginas (después de la Ola 3, TD-060).
- **Remediación propuesta:** un diseño base con fragmentos (cabecera, navegación, mensajes, CSRF), un enlace de salto, puntos de referencia, `hx-confirm` en los seis borrados y una revisión con un lector de pantalla; las pruebas de accesibilidad automáticas (axe) en el CI.
- **Criterio de cierre:** una sola declaración de cabecera, cero alertas de axe de nivel serio y los borrados con confirmación.
- **Referencias:** ADR-0005, TD-060


#### TD-081 — El reclamo de la bandeja es proporcional a la cola pendiente y toma un bloqueo global

**Rendimiento** · **S4 Baja** · esfuerzo **M** · confianza **Hipótesis** · **Abierta**

- **Evidencia:** `OutboxStore.claim` toma `pg_advisory_xact_lock` en cada pasada y su consulta calcula, con `distinct on`, el primer evento de cada agregado sobre todas las filas pendientes antes de aplicar el `limit`. Con una cola corta es barato; con una ráfaga (por ejemplo, una migración de `CODE_VERSION` que recalcula todos los puntajes) cada pasada cuesta lo que la cola entera. No hay una medición con una cola grande.
- **Interés (qué cuesta no pagarla):** después de una ráfaga, el tiempo por pasada crece y retrasa el recálculo de todos los puntajes; con dos instancias, el bloqueo global las serializa.
- **Disparador:** una ráfaga que deje más de unos miles de eventos pendientes.
- **Remediación propuesta:** medirlo con 50 000 eventos pendientes en una base de pruebas; si el plan lo confirma, acotar el conjunto elegible antes del `distinct on` (ventana por `available_at`) o partir el bloqueo por tipo de agregado.
- **Criterio de cierre:** el tiempo de una pasada con una cola de 50 000 eventos medido y dentro del objetivo, o descartada la hipótesis con esa medición.
- **Referencias:** ADR-0016, TD-018

#### TD-092 — El puesto no declara jornada ni relación, y lo anterior al enlace no se detecta

**Producto** · **S4 Baja** · esfuerzo **M** · confianza **Leída** · **Abierta**

- **Evidencia:** el paso del empleador actual (`tdd/cv-module.md` §15) enlaza el empleo y la empresa cliente con las empresas registradas pero deja fuera la **jornada** (completa, media, nocturna) y la **relación** (empleado, fundador, independiente) de D50, que son datos de presentación y no cambian quién ve a quién. Tampoco se sugieren empresas registradas al declarar un empleo (D4): se enlaza solo por nombre exacto o alias. Las experiencias guardadas antes de la migración quedan sin enlace hasta que `company.member_joined` o `company.aliases_changed` dispare el reenlace.
- **Interés (qué cuesta no pagarla):** el perfil no distingue a quien es fundador de su propia empresa o trabaja de noche, y un perfil anterior al enlace no se detecta como empleado de su empresa hasta el siguiente evento.
- **Disparador:** antes de encender `talent-discovery-identity` (el reenlace inicial), o la revisión visual de la Ola 3.
- **Remediación propuesta:** columnas `schedule` y `relationship` con su catálogo cerrado; las sugerencias de empresa en el formulario; un reenlace inicial al activar la bandera.
- **Criterio de cierre:** el perfil guarda y muestra jornada y relación, el formulario sugiere empresas registradas y una experiencia previa al enlace se detecta sin esperar a otro evento, con pruebas.
- **Referencias:** ADR-0035 D48 a D52, `tdd/direct-messaging-and-talent-discovery.md` §2

#### TD-091 — Los mensajes no se cifran a nivel de aplicación

**Seguridad** · **S3 Media** · esfuerzo **M** · confianza **Hipótesis** · **Abierta**

- **Evidencia:** el diseño de la mensajería (ADR-0034) protege el contenido con RLS, sin copia en logs y el cifrado en reposo del proveedor; descarta el cifrado de extremo a extremo porque impediría moderar lo reportado. No hay cifrado de columna por la aplicación.
- **Interés (qué cuesta no pagarla):** una filtración de la base expondría conversaciones en claro; el contenido es el dato personal más libre que guarda el sistema.
- **Disparador:** la revisión legal (TD-052), una auditoría externa o abrir la función a usuarios reales.
- **Remediación propuesta:** cifrar `messages.body` con una clave de aplicación gestionada fuera de la base (con rotación), descifrando solo al servir la conversación; decidir qué pasa con la lectura del operador de una conversación reportada.
- **Criterio de cierre:** una prueba demuestra que el contenido en la base no es legible sin la clave y que la moderación sigue funcionando.
- **Referencias:** ADR-0034 §Consecuencias, `tdd/direct-messaging-and-talent-discovery.md` §9

#### TD-090 — Los CV en PDF usan la fuente estándar: un carácter fuera de Latin-1 se sustituye

**Calidad** · **S4 Baja** · esfuerzo **S** · confianza **Leída** · **Abierta**

- **Evidencia:** el generador de CV (`tdd/cv-module.md` §10.11) usa las fuentes estándar del PDF (Helvetica) para no depender de archivos de fuentes. Cubren el español, pero un carácter fuera de su juego (otro alfabeto, emojis) se sustituye sin romper el documento (`ThymeleafPdfCvRendererTest.aCharacterOutsideTheStandardFontDoesNotBreakTheDocument`).
- **Interés (qué cuesta no pagarla):** el CV de alguien con un nombre en otro alfabeto sale con ese texto degradado.
- **Disparador:** una persona o una marca que necesite un alfabeto no latino, o la revisión visual de la Ola 3.
- **Remediación propuesta:** incrustar una fuente con licencia libre y amplia cobertura (por ejemplo Noto Sans) en `cv-module/src/main/resources/pdf-fonts/` y registrarla en el renderizador; medir el tamaño de los PDF antes y después, que crece con la fuente incrustada.
- **Criterio de cierre:** un CV con un nombre en cirílico, griego y japonés se genera con los caracteres legibles, con prueba.
- **Referencias:** ADR-0006, `tdd/cv-module.md` §10.11

#### TD-083 — Imagen sin firma ni atestación de procedencia

**Seguridad** · **S3 Media** · esfuerzo **M** · confianza **Leída** · **Planificada**

- **Evidencia:** el CI construye la imagen y la escanea con Trivy, y desde TD-R74 publica su SBOM, pero la imagen no se sube a ningún registro (`cd-staging.yml` es un marcador de posición, ADR-0026 espera la elección del proveedor). Una firma (`cosign`) y una atestación de procedencia se asocian al digest de una imagen en un registro; sin él no hay a qué adjuntarlas.
- **Interés (qué cuesta no pagarla):** no se puede probar que lo desplegado salió del CI de este repositorio y no de otra parte; es el eslabón que cierra la cadena de suministro (A08 de OWASP).
- **Disparador:** al elegir el registro de imágenes (ADR-0026).
- **Remediación propuesta:** al publicar la imagen en el registro, `cosign sign` sin llave (identidad del flujo de GitHub) y `actions/attest-build-provenance` sobre el digest, con permisos `id-token` y `attestations` solo en ese job; verificar con `cosign verify` en el despliegue y exigirlo allí. El repositorio es público, así que la atestación está disponible.
- **Criterio de cierre:** el despliegue a *staging* rechaza una imagen sin firma válida del flujo `ci-backend` en `main`.
- **Referencias:** ADR-0026, TD-R74, `docs/04-security/security-audit-2026-12.md`

#### TD-060 — Los correos son texto plano

**Producto** · **S4 Baja** · esfuerzo **S** · confianza **Leída** · **Planificada**

- **Evidencia:** `NoticeEmailComposer` arma texto plano; ADR-0022 preveía una plantilla de Thymeleaf.
- **Interés (qué cuesta no pagarla):** el correo se ve sin marca ni formato.
- **Disparador:** la refactorización de todas las páginas, después de la Ola 3.
- **Remediación propuesta:** plantilla HTML con la nueva interfaz, manteniendo la parte de texto.
- **Criterio de cierre:** el correo sale con HTML y texto, probado contra Mailpit.
- **Referencias:** ADR-0022, `docs/03-architecture/tdd/notifications.md` §6

#### TD-059 — Sin rebotes ni quejas del correo

**Operación** · **S3 Media** · esfuerzo **M** · confianza **Leída** · **Abierta**

- **Evidencia:** el envío es por SMTP: el proveedor no avisa de rebotes ni quejas. Solo se escribe a direcciones que Clavaris dice verificadas, lo que reduce pero no elimina el riesgo.
- **Interés (qué cuesta no pagarla):** insistir en direcciones que rebotan o marcan como spam daña la reputación del dominio de envío.
- **Disparador:** tráfico real de correo, o una advertencia del proveedor.
- **Remediación propuesta:** recibir los avisos del proveedor (webhook de Resend) y apagar el correo de la dirección que rebota; reabre la elección SMTP o API del ADR-0022.
- **Criterio de cierre:** una dirección que rebota deja de recibir correo, con su prueba.
- **Referencias:** ADR-0022 (Consecuencias)

#### TD-058 — La parte semántica de la búsqueda no está calibrada ni medida con Ollama

**Rendimiento** · **S3 Media** · esfuerzo **M** · confianza **Leída** · **Abierta**

- **Evidencia:** ADR-0023 usa una similitud mínima de 0.45, un umbral de trigramas de 0.45 y un límite de 800 ms elegidos sin datos; la instrucción de consulta del modelo no se ha comparado. Las pruebas usan un Ollama falso.
- **Interés (qué cuesta no pagarla):** una similitud mínima mal puesta añade vacantes que no tienen que ver o no añade ninguna; y si el modelo no llega en 800 ms, la búsqueda nunca es híbrida.
- **Disparador:** hardware con AVX2 (TD-029) y los pares etiquetados (TD-037).
- **Remediación propuesta:** medir la latencia de un vector de consulta y ajustar los umbrales con consultas etiquetadas.
- **Criterio de cierre:** medición archivada y valores justificados.
- **Referencias:** ADR-0023, ADR-0018

#### TD-057 — La Secret Key de borrado no está creada en ningún entorno real

**Operación** · **S2 Alta** · esfuerzo **S** · confianza **Leída** · **Planificada**

- **Evidencia:** todo lo que depende del repositorio está hecho (script, variables en el contenedor, arranque que falla en `prod`, reintento y alerta; `tdd/account-lifecycle.md` §10), pero no existe ningún entorno donde crear la clave.
- **Interés (qué cuesta no pagarla):** sin la clave no se puede cumplir BR-DATA-06; en `prod` la aplicación ni arranca.
- **Estado al 30-nov-2026:** JobSeeker no tiene ningún entorno desplegado (`cd-staging.yml` es un marcador de posición y ADR-0026 sigue propuesto). Clavaris sí tiene un entorno de preproducción, pero su máquina estaba apagada ese día y su último despliegue registrado (25-nov-2026) falló; el anterior fue correcto. No se ha comprobado que la organización de JobSeeker exista en él.
- **Disparador:** al crear *staging* y producción (ADR-0026).
- **Remediación propuesta:** con los requisitos de `tdd/account-lifecycle.md` §10.2 cumplidos, seguir sus pasos en cada uno, con la credencial de plataforma de su Clavaris.
- **Criterio de cierre:** `scripts/clavaris-secret-key.sh verify` pasa en cada entorno real.
- **Referencias:** ADR-0013, ADR-0026, `docs/03-architecture/tdd/account-lifecycle.md` §10

#### TD-037 — El puntaje se publica sin calibrar: `α`, pesos y Platt son valores iniciales

**Calidad** · **S2 Alta** · esfuerzo **M** · confianza **Leída** · **Planificada**

- **Evidencia:** El puntaje es **preliminar** (ADR-0030): la respuesta lleva `calibrated: false`, `jobseeker_matching_scoring_calibrated` vale 0 y arranca un aviso en el registro; los pesos son los de `03-lld.md` §2.3, `α = 0,30` y la completitud mínima 0,5 son los iniciales. **Las herramientas para cerrarlo ya existen y están probadas** (`scripts/eval/matching_eval.py`: `calibrate`, `emit-config`, que se niega si no se cumple el protocolo, y `retrieval-recall` para el control C1); lo que falta son **datos reales**. Con embeddings reales el coseno vacante-candidato va de 0,17 a 0,85, así que sin calibrar el semántico comprime el rango.
- **Interés (qué cuesta no pagarla):** La métrica de éxito «precisión ≥ 0,85» no puede medirse con un puntaje sin calibrar, y el orden de los sugeridos puede estar sesgado por la compresión del coseno.
- **Disparador:** Pares etiquetados reales (protocolo de 300 pares del ADR-0018).
- **Remediación propuesta:** Elegir parte de los pares entre las valoraciones con desacuerdo (`GET /api/v1/admin/matching/feedback`, BR-MATCH-11; nunca como etiquetas). Etiquetar los pares con dos personas independientes (κ ≥ 0,6); `calibrate` para ver el ajuste fuera de pliegue; `retrieval-recall` (C1, ≥ 0,95); fijar el umbral contrafactual (C5); `emit-config` y pegar las dos propiedades.
- **Criterio de cierre:** Parámetros ajustados y archivados, precisión con intervalo de confianza sobre la reserva, y `calibrated: true` en producción.
- **Referencias:** ADR-0017 decisiones 5 y 12; ADR-0030; `12-lectura-por-lotes-y-persistencia-del-puntaje.md` §5; `scripts/eval/README.md`

#### TD-038 — El puntaje compara habilidades por texto y alias, no por concepto de la taxonomía

**Dominio** · **S3 Media** · esfuerzo **M** · confianza **Leída** · **Planificada**

- **Evidencia:** Desde TD-R71 cada habilidad del candidato y cada requisito de habilidad guardan su enlace a un concepto de ESCO (o local) cuando la etiqueta es exacta e inequívoca, pero el puntaje lo ignora a propósito (decisión del responsable, 08-dic-2026): sigue comparando por `SkillNames.key` más los 36 grupos de alias (TD-R32). Algunas etiquetas de ESCO llevan a conceptos más amplios (hallazgo de la importación real, `tdd/cv-module.md` §10.9), así que comparar por concepto sin medirlo podría juntar lo que no es igual. Tampoco existe el escalón de embeddings del ADR-0019 (control D3), que necesita umbrales calibrados. La **experiencia relevante** ya está (`tdd/matching-module.md` §15, código del algoritmo 3), con umbrales provisionales que se fijan con TD-037.
- **Interés (qué cuesta no pagarla):** Sinónimos fuera de los grupos de alias siguen sin coincidir en el puntaje aunque ya estén enlazados al mismo concepto.
- **Disparador:** Pares etiquetados de TD-037 disponibles para medir el efecto.
- **Remediación propuesta:** Comparar por concepto cuando ambos lados están enlazados (con la semilla local en lugar de `SkillAliases`), medir con el conjunto dorado y la ejecución nocturna que no empeora el orden, y construir el escalón 2 con su control D3.
- **Criterio de cierre:** Sinónimos conocidos cubren el mismo requisito, el orden del conjunto dorado no empeora, y la ejecución nocturna con el modelo real pasa con la experiencia ponderada.
- **Referencias:** ADR-0019; `tdd/cv-module.md` §10.9; `12-lectura-por-lotes-y-persistencia-del-puntaje.md` §4

#### TD-049 — Fin de soporte de Spring Boot 4.2 (31-dic-2027)

**Plataforma** · **S3 Media** · esfuerzo **L** · confianza **Medida** · **Planificada**

- **Evidencia:** ADR-0014 (versión 1.3) fija Boot 4.2.x, cuyo soporte de código abierto termina el 31-dic-2027 según endoflife.date. Sustituye a TD-023, la de la 4.1, que se cerró al subir a la 4.2.
- **Interés (qué cuesta no pagarla):** Sin parches de seguridad después de esa fecha.
- **Disparador:** 2027-09-30 (inicio de la subida).
- **Remediación propuesta:** Subida a la *minor* vigente con la suite completa, la CI y la prueba de humo del JAR como red, como se hizo con la 4.2.
- **Criterio de cierre:** Aplicación en la última versión menor soportada.
- **Referencias:** `docs/03-architecture/adr/0014-baseline-spring-boot-4-and-dependency-hygiene.md`

## 6. Deuda resuelta

| ID | Título | Tipo | Sev | Fecha | PR o decisión | Cómo se resolvió |
|---|---|---|---|---|---|---|
| TD-R01 | Intermitencias por el sondeador real que robaba filas a las pruebas | Pruebas | S3 | 2026-11-18 a 2026-11-24 | #21, #31 | Anotación `@WithoutOutboxScheduler` y una prueba guarda por clase que lo verifica. Aplicada a `OutboxPollerIntegrationTest`, `ClavarisWebhookIntegrationTest` y `MigrationsIntegrationTest`. |
| TD-R02 | Un nivel de habilidad ausente se leía como 0 (`wasNull` tras otra lectura) | Código | S2 | 2026-11-23 | #28 | Corregido el orden de lectura; pruebas contra Postgres real y de extremo a extremo. |
| TD-R03 | Importes de distinta escala eran datos distintos y un reenvío subía la versión | Código | S2 | 2026-11-23 | #28 | Escala fija de dos decimales en `SalaryExpectation`; pruebas a nivel de dominio, JDBC y API. |
| TD-R04 | Ayudantes de entrada web copiados en cuatro controladores | Código | S3 | 2026-11-24 | #29 | Extraídos a `WebInputs`. |
| TD-R05 | La configuración de `cv` importaba un tipo de `auth` (violación de ARCH-04) | Arquitectura | S2 | 2026-11-23 | #24 | Adaptador registrado como componente; la configuración solo ve el puerto de `cv`. |
| TD-R06 | `nomic-embed-text` como modelo por defecto medido peor que una línea base léxica | Arquitectura | S2 | 2026-11-18 | ADR-0018 | Modelo provisional `qwen3-embedding:0.6b` y calibración obligatoria por modelo. |
| TD-R07 | La anonimización conservaba habilidades, salario y disponibilidad | Privacidad | S2 | 2026-11-24 | #31 | Se anulan o borran; restricción `CHECK` en la base de datos; BR-DATA-05 y política de privacidad (borrador) actualizados. |
| TD-R08 | Migraciones rechazadas por el lint (`smallint`, `drop not null`) | Operación | S4 | 2026-11-24 | #28, #31 | `integer` en el nivel de habilidad y excepción documentada con su razón en la migración de anonimización. |
| TD-R09 | La comprobación de capacidad se repetía al reemplazar un conjunto (antes TD-003) | Rendimiento | S4 | 2026-11-24 | #33 | Se comprueba una sola vez, antes de validar los datos; prueba que cuenta una llamada por operación. |
| TD-R10 | La cuenta se resolvía varias veces por petición (antes TD-004) | Rendimiento | S3 | 2026-11-24 | #33 | `RequestScopedActorResolution` recuerda la resolución solo dentro del ámbito que abre `ActorFilter`. Lectura del perfil de candidato: de 6 a 5 consultas; reemplazo de un conjunto: de 3 resoluciones de cuenta a 1. Prueba de extremo a extremo que cuenta las llamadas reales. |
| TD-R11 | Inserciones fila por fila al reemplazar conjuntos (antes TD-006) | Rendimiento | S3 | 2026-11-24 | #33 | Una sentencia `unnest` por conjunto; 100 habilidades cuestan 2 sentencias en vez de 101. Prueba que cuenta las sentencias que llegan al controlador JDBC. |
| TD-R12 | Monitor global en el limitador de tasa (antes TD-007) | Concurrencia | S3 | 2026-11-24 | #33 | La ruta caliente lee un `AtomicReference` sin monitor; solo la conexión inicial y su reintento sincronizan. Prueba que falla si se restituye el `synchronized`. |
| TD-R13 | Registro INFO en cada lectura de perfil (antes TD-008) | Operación | S4 | 2026-11-24 | #33 | Las dos lecturas registran en DEBUG; la métrica sigue contando cada una. |
| TD-R14 | La memoria por petición de TD-004 tenía límites implícitos: dependía de qué petición hubiera enlazada al hilo y de que cada caso de uso futuro se acordara de invalidarla (hallazgo al pagar TD-004) | Concurrencia | S2 | 2026-11-24 | #33 | El ámbito es explícito (lo abre y cierra `ActorFilter`; sin él no se recuerda nada) y toda escritura de `accounts` avisa por `AccountChangeObserver` desde el adaptador que escribe. Una prueba estructural falla si aparece un escritor de `accounts` que no avise. Decisión: no se recuerdan los rechazos (no ahorran nada y «sin aprovisionar» rompería la carrera del primer acceso). |
| TD-R15 | Los consumidores del sondeador corrían dentro de la transacción de reclamo (antes TD-001) | Arquitectura | S2 | 2026-11-24 | #34 | Reclamo corto con arrendamiento y despacho sin transacción ni bloqueos de fila; un evento que mata el proceso en bucle acaba en FAILED. ADR-0016 enmendado. Pruebas contra Postgres real y verificación restaurando el comportamiento anterior. |
| TD-R16 | La promesa de orden por agregado de ADR-0016 no se cumplía (antes TD-018) | Concurrencia | S2 | 2026-11-24 | #34 | El reclamo toma como mucho un evento por agregado, el de menor versión, y ninguno si hay otro en vuelo; un reintento en espera no bloquea a los siguientes. Prueba con cuatro instancias y contrato de nombres de los consumidores. |
| TD-R17 | Qué conserva la copia del perfil de la postulación al anonimizar (antes TD-019) | Privacidad | S2 | 2026-11-24 | #34 | Decisión D5 resuelta: la copia pierde `canonical_text` y `canonical_hash`; las fotos del score nunca guardan texto del candidato. En el TDD de `matching` y en el modelo de datos, con su criterio de aceptación. |
| TD-R18 | Redacción de datos personales del texto libre antes del embedding (antes TD-021) | Privacidad | S2 | 2026-11-24 | #34 | `PiiRedactor` y un `EmbeddableText` que solo se construye redactado; `EmbeddingClientPort` solo acepta ese tipo, así que el compilador lo garantiza. Queda TD-027 para los nombres propios. |
| TD-R19 | Índice `idx_outbox_aggregate` sin lector (antes TD-009) | Rendimiento | S4 | 2026-11-24 | #34 | Descartada: el nuevo reclamo lo usa para comprobar si un agregado tiene un evento en vuelo. |
| TD-R20 | Un solo hilo para todas las tareas programadas (antes TD-002) | Concurrencia | S3 | 2026-11-24 | #35 | Planificador de cuatro hilos configurable (`SCHEDULER_POOL_SIZE`). Prueba de que una tarea lenta no retrasa a otra; lo necesitaba el trabajador de embeddings, que llama a Ollama durante segundos. |
| TD-R21 | Sin métricas de frescura de los embeddings (parte de TD-029) | Operación | S3 | 2026-11-24 | #35 | Histograma edición→vector con el objetivo de 120 s como cubo, edad del trabajo listo más viejo y profundidad por estado; tres alertas probadas con `promtool` y tres paneles. La medición con un Ollama real sigue abierta en TD-029. |
| TD-R22 | Cualquier reclutador podía publicar sin límite (antes TD-030, parte) | Seguridad | S2 | 2026-11-24 | #38 | Verificación de la cuenta (`UNVERIFIED`, `VERIFIED`, `SUSPENDED`) en `auth`, topes de vacantes publicadas por confianza (2 y 100 por defecto) y puerta al publicar o reabrir, con candado por reclutador contra la carrera. 25 pruebas de punta a punta, una repetida en 25 rondas; sin el candado falla en la ronda 4. Lo que queda (quién verifica y las sugerencias) es TD-032. |
| TD-R23 | Reglas de formato repetidas en `cv` y a punto de repetirse en `job` (antes TD-031) | Código | S4 | 2026-11-24 | #36 | `FormatRules` y `SalaryRules` en `common`, con pruebas propias; se borró `CandidateRules` de `cv` y la validación del salario quedó en un solo lugar, para que `job` las use en vez de copiarlas. Las pruebas existentes de `cv` pasan sin cambios. De paso, una moneda inexistente ya no deja el salario marcado como utilizable. |
| TD-R24 | El lado de la vacante de `embedentity` no existía (antes TD-028) | Arquitectura | S3 | 2026-11-25 | #39 | `EmbedJob` con su cola compartida con los perfiles, `JobSignals` y su lectura anticorrupción sobre `getjobsignals`, el consumidor de los siete eventos de `job`, las copias `published` y `recruiting_stage` (BR-MATCH-08) y una migración que admite vacantes en la cola. Solo una vacante publicada se embebe; cerrar conserva el vector y reabrir no llama al modelo. Nueve escenarios de punta a punta desde la API de `job`. |
| TD-R25 | Sin validar el contrato del cliente de embeddings con un Ollama real (parte de TD-029) | Operación | S3 | 2026-11-25 | #40 | `OllamaEmbeddingClientRealTest`, repetible con `OLLAMA_REAL_URL` y omitida por defecto, comprueba contra Ollama 0.40.17: dimensión 1024, norma 1, el 400 de `truncate=false` que el cliente trata como rechazo, que otra dimensión de columna se rechaza, que un servidor caído es no disponible y una sanidad semántica. Cambiar `truncate` a `true` la hace fallar. Quedó anotado que cambiar `num_ctx` o `num_thread` recarga el modelo. |
| TD-R26 | Nadie verificaba a los reclutadores (antes TD-032, parte) | Seguridad | S2 | 2026-11-25 | #41 | Canal `PUT /api/v1/admin/recruiters/{id}/verification` solo para operadores (lista de configuración, vacía por defecto; `404` para quien no lo es), sin decidir sobre uno mismo y con cada cambio en `audit_log` en la misma transacción, sin datos personales. Verificar sube el tope de publicación de TD-030: probado de punta a punta. La vía automática por correo queda para cuando haya proveedor de correo; las sugerencias que exijan `VERIFIED` son TD-033. |
| TD-R27 | Las sugerencias no exigían un reclutador verificado ni cuota de perfiles vistos (antes TD-033) | Seguridad | S2 | 2026-11-25 | #42 | `suggestcandidatesforjob` niega con `403` a quien no sea `VERIFIED` (antes de tocar la vacante), exige ser dueño de una vacante publicada y cuenta como visto cada perfil único mostrado (200 por 24 h, configurable, `429 QUOTA_EXCEEDED`), bajo un candado por reclutador y en la misma transacción que `profile_view_log`; la cuota vive en la base y no en Redis, así no hay un camino en que una caída la deje pasar. Endpoint con su propio límite de tasa (10/min). Probado de punta a punta; la respuesta no lleva similitud ni datos personales. |
| TD-R28 | Recuperación vectorial con filtros sin validar ni aplicar (antes TD-012) | Rendimiento | S2 | 2026-11-25 | #43 | `nearestDiscoverable` fija `hnsw.iterative_scan = relaxed_order` y `ef_search` no menor que la página, local a la transacción y con reordenado exterior; `ef_search` configurable (100). Medido con la consulta real y el HNSW forzado (comprobado por `EXPLAIN`): con un 90 % de vectores de otro modelo, sin la regla una página de 50 devuelve 3,6 filas (recall 0,07) y con ella 50 filas con recall ≈ 0,95; sin coste de latencia medible (p50 ≈ 30 ms). Prueba de regresión y medición repetible en `11-medicion-recuperacion-vectorial-y-latencia-de-embeddings.md`. |
| TD-R29 | Los sugeridos solo devolvían el orden: sin puntaje, prioridad, exclusión ni tarjeta (antes TD-034) | Dominio | S2 | 2026-11-25 | #44 | Puntaje explicable de seis dimensiones más la afinidad semántica con `α` visible, completitud mínima, `algorithm_version` por *hash* de pesos y calibración y marca de no calibrado; desempate `OPEN_TO_WORK` con una tolerancia de un punto, configurable (BR-MATCH-07, ADR-0030), que respeta la exclusión (BR-MATCH-09) preguntándola a `cv`; tarjeta enmascarada con el titular redactado (REQ-C-07). Propiedades probadas (límites, idempotencia, monotonía y C3) y de punta a punta con la exclusión, la completitud y sin datos personales ni coseno crudo en la respuesta. Lo que queda fuera: TD-036 a TD-039. |
| TD-R30 | Puntuar 200 recuperados leía sus perfiles uno a uno (antes TD-039) | Rendimiento | S3 | 2026-11-25 | #45 | Lectura por lotes en `auth` (`ResolveActorsUseCase`), `cv` (`GetProfileSnapshotsUseCase`, `GetVisibleAvailabilitiesUseCase`) y `matching`; la individual es el caso de una cuenta. Medido con 200 candidatos: **p50 1.246 ms a 118 ms**, de ≈ 2.400 consultas a ≈ 20 fijas; probado que el número de sentencias no crece con los perfiles y que ningún adaptador de producción olvida el método por lotes (`BatchReadsAreOverriddenTest`). |
| TD-R31 | El puntaje no se persistía, cacheaba ni recalculaba, y el candidato no veía el suyo (antes TD-036) | Dominio | S3 | 2026-11-25 | #46 | Tablas del puntaje vigente, fotos y copia del perfil canónico; casos de uso `calculatecompatibilityscore`, `recomputescoresforentity`, `explainscore` (con «qué pasaría si»), `snapshotapplicationprofile` y `migratealgorithmversion`; endpoints del candidato con su visibilidad y «actualizando…»; anonimización que conserva el par y el puntaje. Sin caché en Redis (ADR-0031, aprobado). Lo que depende de `ats` queda en TD-040. |
| TD-R32 | Habilidades por texto normalizado sin alias (parte de TD-038) | Dominio | S3 | 2026-11-25 | #47 | 36 grupos de alias inequívocos («JS» = «JavaScript», «k8s» = «Kubernetes»); una prueba garantiza que ningún nombre está en dos grupos y otra que lo que solo se parece («Spring» y «Spring Boot») no se une. El código del algoritmo pasa a 2 para que la migración recalcule los puntajes guardados. La taxonomía y la experiencia relevante siguen en TD-038. |
| TD-R33 | Un objeto del almacén podía quedar huérfano si el alta del CV fallaba al confirmar (antes TD-041) | Datos | S4 | 2026-11-26 | #51 | `reconcileorphancvfiles`, cada 6 h: lista los objetos `cv/` por páginas y borra los que no tienen versión viva, también los que dejó un borrado por anonimización que agotó sus reintentos. No juzga objetos de menos de 24 h, nunca borra una clave de formato ajeno y se frena sin borrar nada si una pasada halla más de 500. Probado contra PostgreSQL y SeaweedFS reales. |
| TD-R34 | Las marcas de la bandeja no comprobaban el arrendamiento y un lote lento lo dejaba vencer en vuelo | Concurrencia | S2 | 2026-11-27 | #53 | Marcas con el intento como testigo de propiedad (solo escribe quien tiene el arrendamiento vigente) y, pasado el 80 % del arrendamiento, las filas sin despachar se devuelven con su intento. Probado contra Postgres. |
| TD-R35 | La cola de embeddings tenía el mismo fallo: lote de 10 llamadas de hasta 60 s con arrendamiento de 5 min | Concurrencia | S2 | 2026-11-27 | #53 | Mismo testigo de propiedad en `complete`, `retryAt` y `fail`; `release` devuelve el intento; el trabajador no empieza un trabajo fuera del margen. |
| TD-R36 | Guardar puntajes podía bloquearse mutuamente y un cálculo antiguo pisaba uno reciente | Concurrencia | S3 | 2026-11-27 | #53 | Filas ordenadas por par antes del *upsert*; las columnas del puntaje se quedan con el cálculo más reciente y el motivo se sigue combinando. La sentencia es una constante entera, sin partes armadas al ejecutar (lo exigió el análisis de seguridad de Sonar). Prueba con escrituras cruzadas concurrentes. |
| TD-R37 | Recalcular un perfil leía cada vacante por separado (hasta 400 consultas por edición) | Rendimiento | S3 | 2026-11-27 | #53 | `GetJobSignalsBatchUseCase` en `job` y `readAll` en `matching`, con métodos por defecto sustituidos en los adaptadores reales (cubiertos por `BatchReadsAreOverriddenTest`). Dos consultas en total. |
| TD-R38 | El registro de perfiles vistos insertaba fila por fila con el candado del reclutador tomado | Rendimiento | S4 | 2026-11-27 | #53 | Una sentencia `unnest` para todos los mostrados. |
| TD-R39 | La foto se decodificaba a resolución completa: hasta ~160 MB de montículo por subida | Operación | S2 | 2026-11-27 | #53 | Decodificación submuestreada con `ImageReadParam` hasta el doble del lado final; probado con una imagen de 4000 × 3000. |
| TD-R40 | Persistencia JDBC sin ADR y con SQL repetido (antes TD-015) | Documentación / Código | S3 | 2026-11-27 | #54 | ADR-0032 (aprobado el 27-nov-2026) registra JDBC explícito con `JdbcClient` y sus reglas; se corrigen `test-strategy.md`, `coding-standards.md`, `data-model.md`, `domain-model.md` y el comentario de `app/pom.xml`, que describían JPA; `JdbcCandidateProfileRepository` lleva sus columnas en una constante y los parámetros comunes en `detailsParams`. |
| TD-R41 | `profile_view_log` crecía sin retención (antes TD-035) | Operación | S3 | 2026-11-27 | #54 | `purgeexpiredprofileviews`: 90 días configurables, nunca menos que la ventana de la cuota; lote diario por tandas de 5 000 sin transacción propia; índice `idx_pvl_viewed_at` creado `CONCURRENTLY`. Pruebas de la política, de las tandas y del borrado contra Postgres. |
| TD-R42 | Sin cabeceras de *proxy* de confianza (antes TD-042) | Seguridad / Operación | S2 | 2026-11-27 | #54 | `forward-headers-strategy: native` con `internal-proxies` desde `TRUSTED_PROXIES`, vacía por defecto (no confía en nadie). Prueba con servidor real: detrás del proxy cada cliente tiene su límite y su esquema; quien no es el proxy no puede falsificarlos; y Tomcat toma la lista vacía como ninguna. |
| TD-R43 | Carrera entre anonimizar un perfil y guardar su vector (antes TD-043) | Privacidad | S3 | 2026-11-27 | #54 | La guarda lee la cuenta `FOR SHARE` en la misma sentencia y espera a la anonimización en curso. Prueba que intercala ambas operaciones y falla con la guarda anterior. |
| TD-R44 | Las subidas retenían una conexión durante el antivirus y el almacén (antes TD-044) | Rendimiento | S3 | 2026-11-27 | #54 | El CV y la foto se escanean, procesan y suben sin transacción; solo el alta va en una transacción corta (`TransactionOperations`). Pruebas que registran qué ocurre dentro y fuera de ella. |
| TD-R45 | `audit_log` sin retención (parte de TD-010) | Operación | S3 | 2026-11-27 | #56 | Retención de 24 meses (`jobseeker.audit.retention`, nunca menos de un año), purga diaria por tandas sin transacción propia y su métrica; índice `idx_audit_at` creado `CONCURRENTLY`. Prueba contra Postgres. |
| TD-R46 | Duplicación estructural en `cv` (antes TD-013) | Código | S3 | 2026-11-27 | #56 | El flujo de las colecciones está una vez en `ProfileItemChanges` sobre `ProfileItemStorePort<T>`; `ProfileChange` y `CandidateChange` delegan en `ChangeRules` lo que repetían. Las 434 pruebas de `cv` pasan sin cambiar ninguna. Los controladores quedan como están (TD-A07). |
| TD-R47 | Nombres de persona frecuentes sin redactar antes del embedding (parte de TD-027) | Privacidad | S3 | 2026-11-27 | #56 | `PersonNames`: un nombre de pila hispano frecuente seguido de un apellido frecuente se sustituye por `[persona]`, con o sin tildes. Prima la precisión: tecnologías, lugares y nombres de pila sueltos no se tocan; pruebas de ambos lados. |
| TD-R48 | La espera del cerrojo de vitalidad bloqueaba hilos de petición hasta 10 s (antes TD-046) | Concurrencia | S4 | 2026-11-27 | Rama `chore/quick-debt-fixes` | `lock-wait` por defecto de 250 ms: quien no obtiene el cerrojo sigue con el estado que tenía, dentro del margen. Las pruebas del coordinador ya fijan que, al rendirse, la petición sigue viva y se cuenta. |
| TD-R49 | Reemplazar los requisitos de una vacante insertaba fila por fila (antes TD-047) | Rendimiento | S4 | 2026-11-27 | Rama `chore/quick-debt-fixes` | Una sentencia `unnest … with ordinality`; prueba de conteo: 1 o 30 requisitos cuestan las mismas 2 sentencias. |
| TD-R50 | La purga de la bandeja leía `Instant.now()` (antes TD-025) | Código | S4 | 2026-11-27 | Rama `chore/quick-debt-fixes` | `Clock` inyectado en el planificador; prueba con reloj fijo de los cortes de 7 y 30 días. |
| TD-R51 | `Stamp` aplicado a medias en `cv` (antes TD-014) | Código | S4 | 2026-11-27 | Rama `chore/quick-debt-fixes` | `ProfileChange`, `CandidateChange`, `SaveProfessionalProfileService` y `ManageAvailabilityExclusionsService` reciben un `Stamp` en lugar de `Clock` y `Supplier<UUID>` sueltos. |
| TD-R52 | El `Dockerfile` compilaba con una imagen de Java 26 (antes TD-024) | Operación | S4 | 2026-11-27 | Rama `chore/quick-debt-fixes` | `maven:3.9-eclipse-temurin-25-noble` fijada por *digest*; el comprobador de bytecode de Java 25 se conserva como red. ADR-0014 lo anota. |
| TD-R53 | Buscar pares de versiones viejas recorría la tabla entera (antes TD-045) | Rendimiento | S4 | 2026-11-27 | Rama `chore/quick-debt-fixes` | El filtro `<>` pasa a dos rangos sobre `idx_csc_version`. Prueba con 20 000 filas y `EXPLAIN` sin `Seq Scan`, que falla con el filtro anterior. |
| TD-R54 | La bandeja marcaba los eventos procesados uno por uno (antes TD-011) | Rendimiento | S4 | 2026-11-27 | Rama `chore/quick-debt-fixes` | Una sentencia por pasada al final, con el intento de cada fila como testigo (TD-R34). Prueba: 50 eventos, una sola marca. |
| TD-R55 | El análisis de Sonar del CI descargaba su plugin de Maven Central en cada ejecución y fallaba con un `429` (detectada en los PR #53, #54 y #58) | Operación | S3 | 2026-11-27 | Rama `ci/sonar-own-maven-cache` | Con la caché de `setup-java`, el job restauraba la que guarda el build (sin el plugin de Sonar) y, como la clave coincidía, nunca guardaba la suya. Ahora usa `actions/cache` con su propia clave (`sonar-maven-…`): descarga todo una vez y lo guarda, así que no vuelve a descargar mientras no cambien los `pom.xml` (y, si cambian, parte de su caché anterior). Comprobado en el PR #59: «Cache saved with key: sonar-maven-Linux-…». No puede partir de la caché de `setup-java`, porque `actions/cache` solo restaura cachés de las mismas rutas. |
| TD-R56 | `idempotency_keys` sin escritor ni purga (TD-010) | Arquitectura | S4 | 2026-11-27 | Rama `feat/ats-submit-application` | Postular es el primer endpoint con `Idempotency-Key`. Puerto `IdempotencyKeysPort` en `common` y adaptador `JdbcIdempotencyKeys` en `app`: la reserva es un `INSERT … ON CONFLICT DO NOTHING` en la transacción del efecto, así un reintento simultáneo espera al primero y recibe su respuesta, y si el efecto falla la clave queda libre. Purga cada hora con retención de 24 h (`jobseeker.idempotency.retention`, nunca menos de una hora), por tandas y con su métrica. Probado contra Postgres, también la espera entre dos transacciones. |
| TD-R57 | El recálculo no creaba el puntaje de una postulación enviada antes de que existiera el vector | Dominio | S2 | 2026-11-28 | Rama `feat/ats-tracker-and-pipeline` | Encontrada al construir el pipeline: el recálculo solo recorría `compatibility_scores_current`, así que una postulación sin vector al postular quedaba «pendiente» para siempre. Ahora recorre también los pares de `application_profile_snapshots` (índice nuevo `idx_aps_job`) y los guarda con el motivo `APPLIED`. Probado por perfil y por vacante, y que un sugerido sigue sugerido; de punta a punta con el Ollama simulado (postular sin vectores, embeber, y el pipeline pasa de `PENDING` a `OK`), una prueba que falla si se quita la corrección. |
| TD-R58 | Fin de soporte de Spring Boot 4.1 (TD-023) | Plataforma | S3 | 2026-11-28 | #70 y rama `docs/boot-4.2-baseline` | La aplicación pasó a Spring Boot 4.2.0, la última *minor*, con soporte hasta el 31-dic-2027: se cumple el criterio de cierre. Verificado con la CI de `main`, `mvn verify` completo y la prueba de humo del JAR; registrado en el ADR-0014 (versión 1.3). El próximo fin de soporte se sigue en TD-049. |
| TD-R59 | `ats` debe llamar a `snapshotapplicationprofile` al postular y al cambiar de etapa (TD-040) | Dominio | S3 | 2026-11-28 | Rama `feat/ats-decisions-and-screens` | Postular ya lo hacía (#62); `changeapplicationstage` pide ahora la foto `STAGE_CHANGED` en la misma transacción del cambio. Probado de punta a punta con el Ollama simulado: tras postular y mover de etapa, `compatibility_score_snapshots` tiene `APPLIED` y `STAGE_CHANGED`. |
| TD-R60 | Sin pantallas de vacantes: el candidato no podía postular desde la web ni el reclutador llegar a su pipeline (TD-050) | Producto | S3 | 2026-11-28 | Rama `feat/ats-decisions-and-screens` | `listjobpostings` (sub-paso 5 de `job`, filtrado en SQL) con su API, y las pantallas `/app/jobs` (listado), `/app/jobs/{id}` (detalle con el botón de postular, que atiende `tracker` con `submitapplication` y una clave de idempotencia) y `/app/jobs/mine` (con el enlace al pipeline). `JobScreensIntegrationTest` cumple el criterio de cierre: un candidato postula y un reclutador llega a su pipeline solo con el navegador. Crear y editar vacantes sigue por la API (`tdd/job-module.md` §12). |
| TD-R61 | Lote de anonimización sin dueño; descubribilidad al apagar la capacidad (TD-020) | Cumplimiento | S2 | 2026-11-29 | Rama `feat/account-deletion` | TDD `tdd/account-lifecycle.md`. En `auth`: pedir la eliminación (API y pantalla), cancelarla al volver a iniciar sesión, cerrarla y la cascada a Clavaris por la bandeja con la Secret Key de borrado, idempotente sin tomar un 403 por éxito. En `cv`: el lote `anonymizeexpiredaccountdeletions`, una transacción por cuenta. Ya estaba cubierto que una cuenta en gracia o sin la capacidad de candidato no se sugiere, porque `cv` solo trata como candidatas las cuentas que `auth` resuelve con esa capacidad. `AccountDeletionIntegrationTest` lo prueba de punta a punta con un Clavaris falso. |
| TD-R62 | Las vacantes de un reclutador que elimina su cuenta seguían abiertas sin dueño activo (TD-051) | Producto | S3 | 2026-11-29 | Rama `feat/account-deletion` | El responsable aprobó la recomendación: regla BR-JOB-23. Al anonimizar, `job` cierra por el sistema las publicadas (`closeownerpostings`, disparado por `account.anonymized`); durante la gracia no se tocan. Probado en `job` y de punta a punta en `AccountDeletionIntegrationTest`. |
| TD-R63 | Quien dejaba su empresa sin respaldo conservaba el acceso a sus vacantes cerradas y su pipeline (TD-053) | Privacidad | S2 | 2026-11-29 | Rama `feat/account-deletion` | El responsable decidió que los procesos son de la empresa (BR-JOB-26). `PostingAccess` en `job` corta el acceso en cada petición mientras no sea miembro activo; de él dependen `ats` y `matching`. `CompanyBackupIntegrationTest` lo comprueba antes de que se entregue ningún evento. |
| TD-R64 | Los procesos de una empresa sin respaldo quedaban sin gestor (TD-055) | Producto | S2 | 2026-11-29 | Rama `feat/account-deletion` | BR-JOB-27: el operador las lista y asigna a otro miembro de la misma empresa, con auditoría y aviso. Probado en `job` y de punta a punta. |
| TD-R65 | No se podía volver a invitar desde la empresa nueva a candidatos de procesos anteriores (TD-056) | Producto | S3 | 2026-11-29 | Rama `feat/account-deletion` | Con las opciones recomendadas que aprobó el responsable (BR-VIS-09 a 11): solo referencia, perfil actual sin contacto, invitación que el candidato acepta postulando, y solo a quien está abierto a trabajar, descubrible y no excluyó al reclutador. |
| TD-R66 | El borrado de identidad en Clavaris se daba por perdido tras 10 intentos de la bandeja (unos minutos), y la Secret Key no llegaba al contenedor | Cumplimiento | S1 | 2026-11-30 | Rama `fix/clavaris-erasure-and-delete-key` | Defecto introducido con TD-R61 y no detectado entonces: sus pruebas no llegaban a agotar los intentos. Ahora `retrypendingidentityerasures` insiste cada hora desde el estado guardado, con dos métricas y la alerta `IdentityErasureOverdue`; `docker-compose.yml` pasa las variables; en `prod` no se arranca sin la clave; y `scripts/clavaris-secret-key.sh` la crea, verifica, rota y revoca (probado contra un Clavaris real aislado). |
| TD-R67 | Los avisos eran solo dentro de la aplicación (TD-054) | Producto | S3 | 2026-12-01 | ADR-0022 | Con el proveedor que eligió el responsable (Resend por SMTP): `account_contacts` (copia del correo, por el inicio de sesión y `account.email_changed`), `EmailSenderPort` con su adaptador SMTP, el consumidor `send-notice-email` por la bandeja, preferencias por categoría y la baja de un clic firmada (RFC 8058). Probado de punta a punta contra un Mailpit real (`NotificationsIntegrationTest`). Sigue pendiente un dominio de envío verificado, TD-059, TD-060 y TD-061 |
| TD-R68 | Los sugeridos no usaban el índice HNSW con 10 000 perfiles y la búsqueda semántica podía perder resultados (TD-062) | Rendimiento | S3 | 2026-12-03 | Rama `feat/load-tests` | Hallado por la primera prueba de carga: la estimación de costo de pgvector no es monótona en `ef_search` (con 10 000 perfiles, 150–201 y 1 000 recorrían la tabla). `nearestDiscoverable` y `nearestPublished` toman siempre el índice con `enable_sort = off` local a la transacción (se restaura tras la consulta) y abren una transacción propia si el llamador no la tiene; la búsqueda gana además el escaneo iterativo y `ef_search` no menor que lo pedido, sin los cuales por el índice devolvía 40 de 100 vacantes. Pruebas con `EXPLAIN` de la consulta real para `ef_search` de 1 a 1 000, control negativo y página completa. Recall@200 con 10 000 perfiles: 0,969 (antes exacto por el recorrido); a 100 personas, sugeridos p95 3,73 → 1,61 s y búsqueda 2,26 → 1,01 s (`load-testing.md` §4.2). |
| TD-R69 | Suite de pruebas con demasiados contextos de Spring (TD-017) | Pruebas | S3 | 2026-12-04 | Rama `test/reduce-spring-contexts` | De 21 contextos a 11, contados por los arranques en un `mvn verify` completo (3 083 pruebas, todas en verde). Tres bases nuevas sobre `SharedIssuerIntegrationTest`, cada una con la unión de configuraciones inocuas para su grupo: `RateLimitedIntegrationTest` (todas las políticas acotadas a la vez; cada prueba usa sus propias cuentas e IP), `ManualOutboxIntegrationTest` (sin planificador de la bandeja, con Mailpit, un Ollama falso y el receptor de webhooks configurado; une bandeja, migraciones, avisos, embeddings, eventos de `cv` y webhook) y `ApiChainIntegrationTest` (rutas de prueba y origen CORS). El espía de la resolución del actor pasa a la base común; la seguridad web y las preferencias usan el emisor compartido; el secreto vacío del webhook pasa a las propiedades de prueba. Quedan aparte solo configuraciones incompatibles: audiencias propias (dejan de aceptar el `client_id`), Redis caído, proveedor caído, proxy de confianza con servidor real, OpenAPI activado y almacén S3. Módulo `app` en local 7:31 → 6:33 (VM con saltos de reloj, no comparable al minuto); `verify` completo en CI de `main` antes del cambio: 4:42 a 5:47 en las tres últimas ejecuciones. La paralelización de pruebas puras queda sin medir: con 11 contextos el arranque ya no domina. |
| TD-R70 | Las solicitudes de información y la invitación directa no salían por correo; los cambios de estado no se agrupaban (TD-061) | Producto | S3 | 2026-12-04 | Rama `feat/eligibility-rules` | Invitación directa de elegibilidad (BR-ELIG-09..13) y solicitudes de información (BR-FUP-01..05) con sus avisos `ELIGIBILITY_INVITATION`, `FOLLOW_UP_REQUEST` y `FOLLOW_UP_ANSWERED`, que salen por correo por el mismo mecanismo; el aviso de cambio de estado no se repite mientras otro igual siga sin leer dentro de una ventana configurable (1 h por defecto, `tdd/notifications.md` §12). |
| TD-R71 | Habilidades sin enlace a la taxonomía (TD-026) | Dominio | S4 | 2026-12-08 | Rama `feat/esco-taxonomy` | ADR-0019 con la opción que eligió el responsable (guardar el enlace, comparar después): ESCO v1.2.1 (es + en) y la semilla local se importan por entorno con `scripts/import-esco.sh` (perfil `taxonomy-import`), en una transacción que registra versión y *hashes* y no repite lo mismo (D2); `cv` enlaza las habilidades del candidato y `job` sus requisitos solo por etiqueta exacta de un concepto, nunca oculta, ambigua ni bloqueada (D4, probado contra Postgres real); una importación re-enlaza lo guardado por la bandeja sin recalcular puntajes; `/creditos` es pública con la atribución y la nota de versión modificada (D1, `WebSecurityIntegrationTest`). D3 pertenece al escalón de embeddings, que no se construye, y pasa a TD-038. |
| TD-R72 | `/actuator/prometheus` y `health` públicos en el puerto de la aplicación (TD-067) | Seguridad | S3 | 2026-12-09 | Rama `feat/deployment-hardening` | Salud y métricas salen por un puerto de gestión aparte (`management.server.port`, 8081; en `prod` solo en el bucle local, en `dev` y en el contenedor en toda la red de Compose, sin publicarse al anfitrión). Se comprobó con servidores reales (`ManagementPortIntegrationTest`: el puerto de la aplicación responde 404 a los tres endpoints), con el jar (`smoke-test-jar.sh`) y con el stack (`smoke-test-stack.sh`: 8080 responde 404 y el 8081 no está publicado). Prometheus y la sonda de Docker apuntan al nuevo puerto. Hallazgo: el puerto de gestión comparte la cadena de seguridad web, así que el `permitAll` sigue en `SecurityConfiguration`; lo que impide leerlo por el 8080 es que los endpoints solo existen en el otro puerto. |
| TD-R73 | Imagen y contenedor sin endurecer (TD-079) | Seguridad | S4 | 2026-12-09 | Rama `feat/deployment-hardening` | `HEALTHCHECK` en la imagen (bash y `/dev/tcp` contra el puerto de gestión, sin curl ni wget) y, en Compose, `read_only` con `tmpfs` en `/tmp`, `cap_drop: [ALL]`, `no-new-privileges` y `pids_limit`; el stack arranca sano así y `smoke-test-stack.sh` comprueba cada ajuste con `docker inspect`. No se probó con el perfil `files` (ClamAV, almacén S3): las subidas usan `/tmp`, que sigue siendo escribible. |
| TD-R74 | Cadena de suministro sin inventario, sin política de reporte ni responsables (TD-071) | Seguridad | S3 | 2026-12-09 | Rama `feat/deployment-hardening` | El CI genera el SBOM CycloneDX de la imagen con Trivy (versión y huella fijadas), comprueba que no esté vacío ni le falte Spring Boot y lo guarda 90 días; `SECURITY` (política de reporte, en la raíz) y `.github/CODEOWNERS`; `third-party/vendored-assets.tsv` y un flujo semanal (`vendored-assets.yml`) que compara htmx con su origen oficial y avisa de versiones nuevas dentro de la mayor. Corrección a la auditoría: la huella de htmx ya la fijaba `VendoredAssetsTest`; lo que faltaba era vigilar las versiones nuevas. La firma de la imagen y la atestación pasan a TD-083 (no hay registro) y el reporte privado a TD-084. |
| TD-R75 | Los registros adjuntaban la excepción completa sin red de seguridad contra datos personales (TD-069) | Privacidad | S3 | 2026-12-09 | Rama `feat/resilience-and-observability-hardening` | `ScrubbingJsonCustomizer` pasa todo texto del JSON de registros (mensaje y `stack_trace`) por `LogScrubber`: correos, JWT, cabeceras `Bearer`/`Basic`, valores de claves duplicadas de Postgres y literales rechazados. Una prueba de integración captura la salida real y falla sin el personalizador. Límite: son patrones, no una garantía; la regla de no registrar datos personales sigue siendo la primera defensa (BR-DATA-01). |
| TD-R76 | El límite de tasa dejaba pasar todo si Redis caía (TD-068) | Seguridad | S3 | 2026-12-09 | Rama `feat/resilience-and-observability-hardening` | Las políticas de inicio de sesión, sugerencias, búsqueda, exportación y subida (`local-fallback: true`) siguen limitando en memoria (`LocalFallbackLimiter`, LRU de 20 000 cubos) mientras Redis no responde; el resto sigue fallando abierto. El contador `jobseeker_ratelimit_total` distingue `unavailable`, `fallback_allowed` y `fallback_limited`, y la alerta `RateLimitStoreUnavailable` (con pruebas de `promtool`) avisa. Límite: el tope es por instancia, no global. |
| TD-R77 | Cada petición pagaba una transacción para resolver al actor y no había dimensionamiento (TD-073) | Rendimiento | S3 | 2026-12-09 | Rama `feat/resilience-and-observability-hardening` | Caché del actor con vigencia corta (`jobseeker.auth.actor-cache.ttl`, 5 s; 0 la apaga) que solo guarda resoluciones correctas y se invalida al instante cuando esta instancia escribe un cambio de cuenta; ADR-0020 enmienda 2 recoge el límite (otra instancia ve el cambio tras `ttl`). Tomcat y Hikari quedan explícitos y configurables por entorno. Pendiente de medir en el servidor real: TD-005 y TD-063; los hilos virtuales NO se activaron porque no se midieron. |
| TD-R78 | Sin mamparos ni cortacircuitos para ClamAV y Clavaris (TD-074) | Resiliencia | S3 | 2026-12-09 | Rama `feat/resilience-and-observability-hardening` | `DependencyGuard` (semáforo sin espera más cortacircuitos por fallos consecutivos con sonda de recuperación) protege el antivirus (la subida responde 503 al instante) y la renovación del token (resultado «transitorio»); métricas `jobseeker_dependency_*` y alertas `DependencyCircuitOpen` y `DependencyBulkheadFull`. Corrección a la ficha: las rutas de Ollama ya tenían semáforo y enfriamiento, y el trabajador es asíncrono, así que no se tocaron. La prueba de caos con Toxiproxy no se hizo (las pruebas simulan la lentitud). Resto: TD-085. |
| TD-R79 | El análisis estático y las pruebas de mutación no cubrían seguridad ni concurrencia y no corrían en el CI (TD-070) | Calidad | S3 | 2026-12-09 | Rama `feat/resilience-and-observability-hardening` | PMD con `errorprone` y `security` completas más cinco reglas de concurrencia (`config/pmd-ruleset.xml`); SpotBugs con FindSecBugs en `verify` (455 avisos revisados, excepciones con motivo en `config/spotbugs-exclude.xml`); `trivy fs` en cada PR (`dependency-scan`); PIT semanal en `mutation.yml` con `common` en 88,5 % y umbral 85 %. Corrección: se pidió también `performance`, pero solo daba ruido (25 `AvoidInstantiatingObjectsInLoops`); se dejó fuera con la medida a la vista. Resto: TD-086. |
| TD-R80 | El almacenamiento de objetos y el correo sin mamparo ni cortacircuitos (TD-085) | Resiliencia | S4 | 2026-12-09 | Rama `feat/storage-guard-and-mutation-baseline` | `DependencyGuard` en las operaciones de red de `S3ObjectStorage` (firmar una URL es local y queda fuera) y en `SmtpEmailSender`; bloques `jobseeker.resilience.storage` y `.mail`. En el correo el valor está en el cortacircuitos: el trabajador de la bandeja es uno solo y con el proveedor caído cada aviso gastaría su tiempo de espera completo. Una dirección rechazada (`SendFailedException`) no cuenta como fallo del proveedor. Las alertas de TD-R78 lo cubren. |
| TD-R81 | Pruebas de mutación sin línea base ni umbral en cuatro módulos (TD-086) | Calidad | S4 | 2026-12-09 | Rama `feat/storage-guard-and-mutation-baseline` | Línea base medida con PIT (`STRONGER`) el 9-dic-2026: `auth` 88,0 %, `matching` 83,2 %, `ats` 82,3 %, `job` 79,3 % (con `common` 88,5 %); `mutation.yml` exige cinco puntos menos en cada uno (83, 78, 77 y 74 %) y la tabla vive en `test-strategy.md` §5.3. Los mutantes sin cobertura (75 a 88 por módulo) no cuentan en el puntaje. Un umbral solo sube. |
| TD-R82 | Trabajos programados sin protección para dos instancias (TD-072) | Operación | S3 | 2026-12-09 | Rama `feat/storage-guard-and-mutation-baseline` | `LeasedTaskScheduler` arrienda cada `@Scheduled` en `scheduled_job_leases` (una sentencia condicional con el reloj de la base; un bloqueo de aviso no sirve con el pooler de Supabase en modo transacción) antes de cada pasada y lo libera al terminar o fallar. Se saltan solo el sondeo de la bandeja y el trabajador de embeddings, que ya reclaman con `SKIP LOCKED`. Límite: si una instancia muere a mitad de pasada, ese trabajo no corre en ninguna hasta que venza el arrendamiento (`jobseeker.scheduling.lease`, 30 min). La prueba usa dos planificadores sobre la misma base real y no dos contextos de Spring (TD-017). |
| TD-R83 | Reporte privado de vulnerabilidades apagado en el repositorio (TD-084) | Seguridad | S4 | 2026-12-09 | Ajuste del repositorio hecho por el responsable | El responsable activó *Private vulnerability reporting* en *Settings → Code security*; `gh api repos/RedeArmy/JobSeeker/private-vulnerability-reporting` devuelve `{"enabled":true}`. `SECURITY.md` ya no indica el respaldo del issue sin detalles. |
| TD-R84 | La caché de banderas recargaba en paralelo y sin memoria negativa (TD-075) | Rendimiento | S4 | 2026-12-10 | Rama `chore/debt-td-084-075-076-080` | `CachedFeatureFlags`: solo un hilo recarga al vencer el TTL y los demás devuelven el valor anterior; tras un fallo de la base no se reintenta durante `failure-backoff` (5 s, configurable). Pruebas con 50 hilos y con la base caída. |
| TD-R85 | Claves foráneas sin índice que empiece por su columna (TD-076) | Rendimiento | S4 | 2026-12-10 | Rama `chore/debt-td-084-075-076-080` | La prueba nueva de `MigrationsIntegrationTest` halló once (una más que la ficha: `candidate_skills.skill_id`, de ESCO). Cuatro se indexan con una migración de `ats` (`create index concurrently`) y las siete restantes llevan su razón escrita en la prueba (filas de cuentas, vacantes, empresas y habilidades nunca se borran). Una clave nueva sin índice ni razón rompe la prueba. Lección: un `create index concurrently` exige desactivar el bloqueo transaccional de Flyway en todo arnés de pruebas cuyo classpath incluya esa migración (`AuthPostgres`, `CvPostgres` y `JobPostgres` lo necesitaron; de lo contrario la migración espera a su propia transacción y la prueba se cuelga más de cinco horas sin mensaje). Ahora los cinco arneses desactivan ese bloqueo y fijan `lock_timeout = 30s` como producción (un bloqueo propio falla en segundos, comprobado: 3 s con `lock_timeout = 3s`), y `FlywayTestHarnessesTest` hace fallar el build si un arnés nuevo lo olvida. |
| TD-R86 | `notification_deliveries` sin retención y seguimiento del candidato sin tope (TD-080) | Datos | S4 | 2026-12-10 | Rama `chore/debt-td-084-075-076-080` | `purgenotificationdeliveries`: borra las entregas cerradas (`SENT`/`SKIPPED`) de más de 90 días (`delivery-retention`, **propuesta por confirmar en la política de privacidad**), por tandas y con índice parcial; las pendientes nunca se tocan (`tdd/notifications.md` §13). `findByCandidate` lleva tope (200, las más recientes primero) que acota también el historial. El tracker pagina en la API (`page`, `size`, `{content, page, size, totalElements}`) y en la pantalla («Más recientes» / «Más antiguas»), y el detalle lee por identificador, no dentro de la lista, para que una postulación antigua no deje de encontrarse (`tdd/ats-tracker-modules.md` §8). |
| TD-R87 | Las acciones masivas no tenían pantalla (TD-088) | Producto | S4 | 2026-12-10 | Rama `feat/auto-archive-closed-postings` | `BulkScreenController` y `ats/bulk.html`, cargada con `hx-get` en el tablero: lista las postulaciones en proceso con casillas, pide **confirmar** diciendo cuántas se afectan y muestra el resultado de **cada** una en palabras; sin la bandera `bulk-application-actions` no pinta nada y las rutas responden `404`. Pruebas unitarias del controlador y de punta a punta con la sesión, el CSRF y la bandera real, incluida una postulación con versión vieja que se explica sin deshacer la otra |
| TD-R88 | Actuar sobre la denuncia de un perfil no lo retiraba de los sugeridos (TD-087) | Producto | S3 | 2026-12-11 | Rama `fix/td-087-hide-reported-profile` | `cv` consume `moderation.report_actioned` (`hidereportedprofile`) y guarda el retiro en `candidate_profile_moderation`, aparte de la elección de la persona; la foto que `cv` entrega dice «no descubrible» y se publica el evento de descubribilidad para que `matching` actúe al instante. Probado de punta a punta: el perfil sale de los sugeridos, su elección y su vector no cambian y volver a elegir «visible» no lo devuelve. La reversión quedó como TD-089 y se pagó en la misma rama (TD-R89) |
| TD-R89 | Un perfil retirado por moderación no tenía cómo volver a ser descubrible (TD-089) | Producto | S4 | 2026-12-11 | Rama `fix/td-087-hide-reported-profile` | `restorereportedprofile` en `cv`: solo un operador (`404` para los demás), quita el retiro, publica el evento de descubribilidad y deja la auditoría, todo en una transacción. API `DELETE /api/v1/admin/moderation/profiles/{id}/removal` y un botón en la cola de atendidas. Vuelve a lo que la persona eligió: si ella lo había ocultado, sigue oculto. Probado de punta a punta con `matching`, incluido el caso de la elección propia y la repetición |
| TD-R90 | La recuperación vectorial no tenía medido su *recall* con filtros restrictivos (TD-082) | Calidad | S2 | 2026-12-12 | Rama `feat/talent-discovery-identity` | El barrido iterativo ya estaba (TD-012); se midió con 30.000 perfiles y 90 % y 98 % filtrados: con la regla la página sale siempre completa (recall 0,89 a 1,00) y sin ella queda en 0,02 a 0,93 con páginas cortas. `hnsw.max_scan_tuples` se deja en el valor de pgvector y se revisa con más de ~100.000 perfiles. Prueba de regresión nueva en `JdbcEmbeddingRetrievalRecallTest`; parámetros en `tdd/matching-module.md` §17. Queda repetir la medición con las subconsultas reales de exclusión, en el paso de elegibilidad de contacto |

## 7. Deuda aceptada

| ID | Título | Decisión | Motivo | Se revisa | Condición de salida |
|---|---|---|---|---|---|
| TD-A01 | El limitador de tasa deja pasar las peticiones si Redis no responde | ADR-0011, ADR-0020 | Es la decisión inversa a un control de acceso y se eligió para que el límite no sea lo que tumbe el servicio. Mitigación: métrica `jobseeker_ratelimit_total{outcome="unavailable"}` y aviso cada 30 s. | 2027-02-01 | Alertar sobre esa métrica en Alertmanager. |
| TD-A02 | Excepciones de squawk que solo son seguras porque aún no hay despliegue: `constraint-missing-not-valid` (12, en `auth` `V20261122100000` y `V20261124150000`, `cv` `V20261124110000`, `V20261126130000` y `V20261208100000`, `job` `V20261208100100`, `matching` `V20261125100000`), `adding-foreign-key-constraint` (1, `cv` `V20261208100000`, la clave de `candidate_skills.skill_id`) y borrados de restricciones o columnas (`ban-drop-constraint`, `ban-drop-column`, `ban-drop-not-null`: 4, en `cv` `V20261124110000` y `V20261126130000`, `matching` `V20261125100000`) | ADR-0027 | Las tablas no existen en ningún entorno desplegado: no hay filas que escanear, escrituras que bloquear ni lectores de lo que se borra. Lista completada el 27-nov-2026: antes solo nombraba dos migraciones. Las otras excepciones (`ban-char-field` para los SHA-256 y los índices concurrentes) tienen motivos permanentes, escritos en cada migración. | Primer despliegue (ADR-0026) | Desde entonces, `NOT VALID` y `VALIDATE` en migraciones separadas, y borrar solo lo que ya no lee ninguna versión desplegada (expandir y contraer). |
| TD-A03 | El puntaje compara habilidades por texto aunque estén enlazadas a la taxonomía | ADR-0019 | Decisión del responsable (08-dic-2026): el enlace se guarda pero no puntúa hasta medir su efecto, porque algunas etiquetas de ESCO llevan a conceptos más amplios. | Pares etiquetados de TD-037 | Ver TD-038. |
| TD-A04 | Un `404` al excluir una cuenta revela si ese UUID existe | `docs/03-architecture/tdd/cv-module.md` §10.4 | Los identificadores son UUID aleatorios de 122 bits, no enumerables; «nunca existió» y «ya no vuelve» responden igual. | 2027-02-01 | Revisar si algún identificador deja de ser aleatorio. |
| TD-A05 | Tope de 500 exclusiones como límite blando | `docs/03-architecture/tdd/cv-module.md` §10.4 | Contar e insertar no es atómico; bajo concurrencia podría pasarse por pocas filas sin consecuencia. | Sin vencimiento | Hacerlo estricto solo si el tope pasa a ser un límite de negocio. |
| TD-A06 | El reclamo de la bandeja está serializado por un bloqueo de aviso global y una fila en vuelo se reentrega al vencer el arrendamiento | ADR-0016 (enmienda 24-nov-2026) | El bloqueo dura milisegundos y hace correcto el orden por agregado; la reentrega tras un fallo del marcado es redundancia, no pérdida, porque los consumidores son idempotentes. Desde TD-R34 el dueño anterior no puede escribir sobre una fila que perdió, y nada se empieza fuera del margen del 80 % del arrendamiento. Desde TD-R54 los eventos despachados se marcan juntos al final de la pasada: si el proceso muere antes, se reentrega la pasada entera (hasta 50 eventos), que los consumidores idempotentes toleran. | 2027-02-01 | Si el volumen hace del bloqueo un cuello de botella, particionar su clave por rango de agregado. |
| TD-A07 | Los controladores de las colecciones de `cv` declaran cada operación por separado | ADR-0010 | Cada endpoint lleva su propia documentación OpenAPI y su DTO; un controlador genérico la empobrecería sin reducir el riesgo, que estaba en el flujo de negocio (pagado en TD-R46). | 2027-05-01 | Una quinta colección, o una herramienta que genere la documentación por colección. |

## 8. Historial de este documento

| Versión | Fecha | Cambio |
|---|---|---|
| 1.0 | 2026-11-24 | Registro inicial: 26 fichas abiertas o planificadas de la auditoría, 8 resueltas con su evidencia y 5 aceptadas con fecha de revisión. |
| 1.1 | 2026-11-24 | Se pagan TD-003, TD-004, TD-006, TD-007 y TD-008 (PR #33) y pasan a resueltas como TD-R09 a TD-R13; TD-R14 registra el límite implícito que apareció al pagar TD-004 y su arreglo. Quedan 18 abiertas o planificadas, 21 resueltas y 6 aceptadas. |
| 1.2 | 2026-11-24 | Se pagan TD-001, TD-018, TD-019 y TD-021 (PR #34) y pasan a resueltas como TD-R15 a TD-R18; TD-009 se descarta (TD-R19) porque el nuevo reclamo usa su índice. Entran TD-027 (nombres propios sin redactar) y TD-A06 (bloqueo de reclamo). Quedan 18 abiertas o planificadas, 21 resueltas y 6 aceptadas. |
| 1.3 | 2026-11-24 | Se paga TD-002 (PR #35, TD-R20) porque el trabajador de embeddings lo exigía. Entran TD-028 (el lado de la vacante de `embedentity`) y TD-029 (medición con un Ollama real); las métricas de frescura de TD-029 se pagan en el mismo PR (TD-R21). Quedan 18 abiertas o planificadas, 21 resueltas y 6 aceptadas. |
| 1.4 | 2026-11-24 | Se paga TD-031 (reglas de formato repetidas en `cv` y a punto de repetirse en `job`, PR #36, TD-R23): se encontró y se pagó en el mismo cambio. Quedan 18 abiertas o planificadas, 22 resueltas y 6 aceptadas. |
| 1.5 | 2026-11-24 | Entra TD-030 (verificación de reclutador y cuotas antes de publicar, D1 del TDD de `job`), que dejó el primer corte de `job` (PR #37). Quedan 19 abiertas o planificadas, 22 resueltas y 6 aceptadas. |
| 1.6 | 2026-11-24 | Se paga la parte de TD-030 que se podía cerrar (puerta de publicar con topes por confianza, PR #38, TD-R22). Lo que queda pasa a TD-032: nadie verifica a los reclutadores y las sugerencias aún no exigen la verificación. Quedan 19 abiertas o planificadas, 23 resueltas y 6 aceptadas. |
| 1.7 | 2026-11-25 | Se paga el canal de verificación de TD-032 (PR #41, TD-R26): un operador verifica, suspende o devuelve a «sin verificar», con auditoría. Entra TD-033: las sugerencias, cuando existan, deben exigir `VERIFIED` y la cuota diaria. Quedan 19 abiertas o planificadas, 24 resueltas y 6 aceptadas. |
| 1.8 | 2026-11-25 | Se paga TD-028 (PR #39, TD-R24): el lado de la vacante de `embedentity`, desbloqueado por `getjobsignals` del #37. Quedan 18 abiertas o planificadas, 25 resueltas y 6 aceptadas. |
| 1.9 | 2026-11-25 | Se paga la parte de contrato de TD-029 (PR #40, TD-R25): el cliente se validó contra un Ollama real. TD-029 sigue abierta con su alcance reducido a la latencia en hardware con AVX2. Quedan 18 abiertas o planificadas, 26 resueltas y 6 aceptadas. |
| 1.10 | 2026-11-25 | Se paga TD-033 (PR #42, TD-R27): los sugeridos exigen un reclutador verificado y cuentan una cuota de perfiles únicos. Se confirma la verificación manual por operadores (ADR-0029). Entran TD-034 (puntaje, prioridad, exclusión y lectura enmascarada) y TD-035 (retención de `profile_view_log`); TD-012 ve cumplido su disparador. Quedan 19 abiertas o planificadas, 27 resueltas y 6 aceptadas. |
| 1.11 | 2026-11-25 | Se paga TD-012 (PR #43, TD-R28): la regla de escaneo iterativo ya estaba medida pero no aplicada; ahora se aplica, se mide con la consulta real y la protege una prueba de regresión. TD-029 sigue abierta: la VM no tiene AVX2, pero el instrumento de medición ya existe y está probado. Quedan 18 abiertas o planificadas, 28 resueltas y 6 aceptadas. |
| 1.12 | 2026-11-25 | Se paga TD-034 (PR #44, TD-R29): puntaje explicable, prioridad por disponibilidad, exclusión y tarjeta enmascarada en los sugeridos. Entran TD-036 (persistencia, caché, recálculo y puntaje del candidato), TD-037 (calibración), TD-038 (taxonomía de habilidades y experiencia relevante) y TD-039 (costo de leer 200 perfiles uno a uno). El ADR-0030 formaliza el desempate por tolerancia, la completitud aplicable y el puntaje preliminar, con un indicador de calibración. Quedan 21 abiertas o planificadas, 29 resueltas y 6 aceptadas. |
| 1.13 | 2026-11-25 | Se paga TD-039 (PR #45, TD-R30): lectura por lotes en `auth`, `cv` y `matching`, medida con 200 candidatos (p50 de 1.246 ms a 118 ms) y protegida por una prueba de arquitectura. Se documenta la regla en `coding-standards.md` §8.1. Quedan 20 abiertas o planificadas, 30 resueltas y 6 aceptadas. |
| 1.14 | 2026-11-25 | Se paga TD-036 (PR #46, TD-R31): puntaje guardado solo para pares con motivo, recalculado dentro del trabajador de la cola, visible al candidato con su «qué pasaría si», migración de versión con fotos y anonimización que conserva el par y el puntaje. El ADR-0031 enmienda la decisión 8 del ADR-0017: sin caché en Redis. Entra TD-040 (`ats` debe llamar a `snapshotapplicationprofile`). Quedan 20 abiertas o planificadas, 31 resueltas y 6 aceptadas. |
| 1.15 | 2026-11-25 | Se paga la parte de aliases de TD-038 (PR #47, TD-R32): 36 grupos de alias inequívocos y el código del algoritmo pasa a 2. TD-037 sigue abierta con las herramientas listas (`emit-config`, `retrieval-recall`), a la espera de pares etiquetados reales; TD-038 sigue abierta por la taxonomía y la experiencia relevante. Quedan 20 abiertas o planificadas, 32 resueltas y 6 aceptadas. |
| 1.16 | 2026-11-26 | TD-016 actualiza su evidencia: el ADR-0021 (almacenamiento de archivos y escaneo de malware) queda aprobado y quedan por escribir los ADR-0022 a 0025. Sin cambios en los recuentos. |
| 1.17 | 2026-11-26 | Subida, consulta y descarga del CV (ADR-0021, sub-paso 7 de `cv`) y borrado físico de sus archivos al anonimizar. Entra TD-041 (objetos huérfanos si un alta falla al confirmar). Quedan 21 abiertas o planificadas, 32 resueltas y 6 aceptadas. |
| 1.18 | 2026-11-26 | Se paga TD-041 (PR #51, TD-R33): reconciliación periódica de CV huérfanos con espera de 24 h y freno ante borrados masivos. Quedan 20 abiertas o planificadas, 33 resueltas y 6 aceptadas. |
| 1.19 | 2026-11-27 | Revisión completa del código como SDE III. Se pagan seis deudas encontradas en ella (TD-R34 a TD-R39): marcas sin testigo de propiedad y lotes que vencían en vuelo en la bandeja y en la cola de embeddings, *upsert* de puntajes propenso a bloqueos mutuos y a escrituras perdidas, lectura de vacantes una a una al recalcular, registro de vistos fila por fila y decodificación de fotos a resolución completa. Entran TD-042 a TD-047. Se corrigen el tablero, que contaba 21 abiertas o planificadas cuando había 20 (12 S3 en vez de 11) y 29 resueltas en vez de 33, la fecha de la cabecera y la evidencia de TD-010, TD-025 y TD-A06. Quedan 26 abiertas o planificadas, 39 resueltas y 6 aceptadas. |
| 1.20 | 2026-11-27 | Fusionado el PR #53: TD-R34 a TD-R39 citan el PR en lugar de la rama, y TD-R36 anota que el *upsert* de puntajes es una constante entera. Sin cambios en el tablero: 26 abiertas o planificadas, 39 resueltas y 6 aceptadas. |
| 1.21 | 2026-11-27 | Se pagan las cinco deudas implementables de mayor prioridad: TD-042 (S2, *proxy* de confianza), TD-015 (ADR-0032 y SQL repetido; su disparador ya había pasado), TD-043 (carrera de anonimización), TD-035 (retención de vistos) y TD-044 (subidas sin transacción larga). Pasan a resueltas como TD-R40 a TD-R44. El responsable aprueba el ADR-0032 y el plazo de 90 días del registro de vistos (`tdd/matching-module.md` §10.6), que también recoge el borrador de la política de privacidad. Quedan 21 abiertas o planificadas (4 S2, 9 S3, 8 S4), 44 resueltas y 6 aceptadas. |
| 1.22 | 2026-11-27 | Se paga TD-013 (TD-R46) y se aceptan sus controladores (TD-A07). TD-010, TD-017 y TD-027 se pagan en parte: la retención de `audit_log` (TD-R45); de 25 a 18 contextos de Spring, con el objetivo revisado a ≤ 12 porque los restantes tienen configuración distinta; y la redacción de nombres frecuentes (TD-R47). TD-010 y TD-027 bajan a S4. Las fichas TD-R40 a TD-R44 citan el PR #54. Quedan 20 abiertas o planificadas (4 S2, 6 S3, 10 S4), 47 resueltas y 7 aceptadas. |
| 1.23 | 2026-11-27 | Se pagan los siete arreglos rápidos, todos S4: TD-046, TD-047, TD-025, TD-014, TD-024, TD-045 y TD-011, ahora TD-R48 a TD-R54. Las fichas TD-R45 a TD-R47 citan el PR #56. Quedan 13 abiertas o planificadas (4 S2, 6 S3, 3 S4), 54 resueltas y 7 aceptadas. |
| 1.24 | 2026-11-27 | Validación completa contra el código. Las 13 abiertas siguen vigentes; se corrigen dos evidencias (TD-016: 40 documentos en revisión, no 35; TD-026: `skill_id` existe pero está vacía). Las 54 resueltas tienen su evidencia en el repositorio y sus 23 PR están fusionados. Se completa TD-A02 (13 excepciones de squawk en 7 migraciones, antes nombraba dos) y se actualiza TD-A06 con el marcado por lotes de TD-R54. Las tablas de resueltas, aceptadas e historial vuelven a orden ascendente, que se había roto desde la 1.19. Sin cambios en el tablero. |
| 1.25 | 2026-11-27 | Se registra y se paga en la misma PR el fallo recurrente del análisis de Sonar en el CI (TD-R55): tres PR seguidas fallaron por un `429` de Maven Central porque el job no tenía caché propia. Quedan 13 abiertas o planificadas, 55 resueltas y 7 aceptadas. |
| 1.26 | 2026-11-27 | Sub-pasos 1 y 2 de `ats` (postular): se paga TD-010 (TD-R56) y TD-040 queda a medias (falta el cambio de etapa). Quedan 12 abiertas o planificadas, 56 resueltas y 7 aceptadas. |
| 1.27 | 2026-11-28 | Sub-pasos 3 y 4 de `ats` (retirar, tracker, pipeline y detalle). Se registra TD-048, el disparador de la proyección del pipeline que D4 pedía anotar, y se resuelve TD-R57, un hueco del recálculo encontrado al construirlo. Quedan 13 abiertas o planificadas, 57 resueltas y 7 aceptadas. |
| 1.28 | 2026-11-28 | Spring Boot 4.2.0 en `main` (PR #70), verificado y registrado en el ADR-0014: TD-023 se resuelve (TD-R58) y TD-049 sigue el fin de soporte de la 4.2. |
| 1.29 | 2026-11-28 | Sub-pasos 5 y 6 de `ats`: la Ola 1 de postulación y pipeline queda completa. TD-040 se resuelve (TD-R59) y se registra TD-050, las pantallas de vacantes que faltan para usar el producto solo con el navegador. |
| 1.30 | 2026-11-28 | TD-050 se resuelve (TD-R60) con `listjobpostings` y las pantallas de vacantes. |
| 1.31 | 2026-11-29 | TD-020 se resuelve (TD-R61) con el ciclo de eliminación de la cuenta. Se registran TD-051 (vacantes de un reclutador eliminado, decisión pendiente) y TD-052 (aceptación de política y términos, bloqueada por la revisión legal). |
| 1.32 | 2026-11-29 | TD-051 se resuelve (TD-R62) con BR-JOB-23. TD-052 pasa a planificada: el mecanismo de aceptación está construido y solo falta la revisión legal y configurar las versiones. La cascada a Clavaris se validó contra una instancia real (`tdd/account-lifecycle.md` §10). |
| 1.33 | 2026-11-29 | TD-R62 se amplía con el reclutador de respaldo (ADR-0024, propuesto). Se registran TD-053 y TD-054. |
| 1.34 | 2026-11-29 | TD-053 se resuelve (TD-R63) con BR-JOB-26. Se registran TD-055 y TD-056. |
| 1.35 | 2026-11-29 | TD-055 y TD-056 se resuelven (TD-R64 y TD-R65). |
| 1.36 | 2026-11-30 | TD-R66 (reintento del borrado en Clavaris y entrega de la clave) y TD-057 (crearla en cada entorno real). |
| 1.37 | 2026-11-30 | TD-057: requisitos para crear la clave y estado de los entornos; sigue sin poder pagarse. |
| 1.38 | 2026-11-30 | TD-058: la parte semántica de la búsqueda (ADR-0023) está sin calibrar ni medir con Ollama. |
| 1.39 | 2026-12-01 | TD-054 se resuelve (TD-R67) con ADR-0022. Se registran TD-059, TD-060 y TD-061. |
| 1.40 | 2026-12-03 | TD-061 se acota: los cambios de estado de una postulación ya salen por correo, detrás de la primera bandera de funcionalidad (ADR-0033). |
| 1.41 | 2026-12-03 | TD-037 gana una fuente para elegir pares: las valoraciones de puntajes (BR-MATCH-11). Sin deuda nueva: la solicitud de contacto (BR-VIS-12) y la valoración quedan completas. |
| 1.42 | 2026-12-03 | Primera prueba de carga (`load-testing.md`): TD-062 (los sugeridos no usaban el índice HNSW con 10 000 perfiles) se registra y se resuelve en el mismo cambio (TD-R68); entra TD-063 (NFR-SCAL-01 sin verificar fuera de la VM de desarrollo). Se recuenta el tablero. |
| 1.43 | 2026-12-04 | Se paga TD-017 (TD-R69): de 21 contextos de Spring a 11 con tres bases de prueba por grupo de configuración. Quedan 17 abiertas o planificadas (5 S2, 8 S3, 4 S4), 69 resueltas y 7 aceptadas. |
| 1.44 | 2026-12-04 | Se paga TD-061 (TD-R70). TD-038 se acota a la taxonomía: la experiencia relevante ya pondera los años por afinidad con la vacante (`tdd/matching-module.md` §15). TD-026 sigue a la espera de la descarga de ESCO. Quedan 16 abiertas o planificadas, 70 resueltas y 7 aceptadas. |
| 1.45 | 2026-12-08 | Se paga TD-026 (TD-R71): taxonomía ESCO importada por entorno y enlace guardado en `cv` y `job`, con los controles D1, D2 y D4. TD-038 se acota a comparar por concepto y al escalón de embeddings (D3); TD-A03 se reescribe en ese sentido, y TD-A02 suma las 4 excepciones de squawk de sus dos migraciones. El tablero se recuenta contra las fichas (en la 1.44 decía 17 abiertas y 69 resueltas; eran 16 y 70). Quedan 15 abiertas o planificadas, 71 resueltas y 7 aceptadas. |
| 1.46 | 2026-12-08 | Entra TD-064: el umbral y las descripciones de la sugerencia del vínculo de una pregunta (BR-APPQ-04) son provisionales. Quedan 16 abiertas o planificadas, 71 resueltas y 7 aceptadas. |
| 1.47 | 2026-12-09 | Entra TD-065 (`RestTemplate` marcado para eliminación en la validación de tokens; única incidencia abierta de SonarCloud en `main`). Se corrige el total del tablero, que decía 15 con 16 filas. Quedan 17 abiertas o planificadas, 71 resueltas y 7 aceptadas. |
| 1.48 | 2026-12-09 | Revisión técnica y de seguridad completa (`docs/04-security/security-audit-2026-12.md`, `docs/05-engineering/senior-code-review-2026-12.md`): entran TD-066 a TD-082 (17 deudas: 1 de severidad S2, 8 de S3 y 8 de S4). Quedan 34 abiertas o planificadas, 71 resueltas y 7 aceptadas. |
| 1.49 | 2026-12-09 | Se pagan TD-067 (puerto de gestión), TD-079 (contenedor y `HEALTHCHECK`) y TD-071 (SBOM, política de reporte, responsables y vigilancia de htmx) como TD-R72 a TD-R74. Entran TD-083 (firma y atestación, a la espera de un registro de imágenes) y TD-084 (reporte privado apagado). Se corrige la ficha original de TD-071: la huella de htmx ya estaba fijada por `VendoredAssetsTest`. Quedan 33 abiertas o planificadas. |
| 1.50 | 2026-12-09 | Se pagan TD-069 (limpieza de registros), TD-068 (respaldo local del límite de tasa), TD-074 (mamparos y cortacircuitos), TD-073 (caché del actor y dimensionamiento) y TD-070 (PMD, SpotBugs, Trivy y PIT en el CI) como TD-R75 a TD-R79. Entran TD-085 (mamparo de almacenamiento y correo) y TD-086 (línea base de mutación). |
| 1.51 | 2026-12-09 | Se pagan TD-085 (mamparo del almacenamiento y del correo), TD-086 (línea base de mutación de `auth`, `matching`, `ats` y `job`) y TD-072 (arrendamiento de trabajos programados) como TD-R80 a TD-R82. TD-066 avanza: la migración de RLS y permisos y sus pruebas están hechas; siguen abiertos la API de datos de Supabase y la comprobación en el proyecto real. |
| 1.52 | 2026-12-09 | Se paga TD-084 (TD-R83): el responsable activó el reporte privado de vulnerabilidades y `SECURITY.md` quedó sin el respaldo. |
| 1.53 | 2026-12-10 | Se pagan TD-075 (una sola recarga de banderas y memoria negativa), TD-076 (índices de claves foráneas y prueba que las vigila) y TD-080 (retención de `notification_deliveries` y paginación del seguimiento del candidato) como TD-R84 a TD-R86. Los arneses de Postgres de las pruebas fijan `lock_timeout` y el bloqueo transaccional de Flyway, y una prueba los vigila. |
| 1.56 | 2026-12-11 | Se registra TD-090: los CV en PDF usan la fuente estándar y un carácter fuera de Latin-1 se sustituye. |
| 1.57 | 2026-12-11 | Se registra TD-091: los mensajes no se cifran a nivel de aplicación. Se escriben los ADR-0025, 0034, 0035, 0036 y 0037 y las enmiendas de ADR-0029 y 0030 (propuestos). |
| 1.58 | 2026-12-11 | TD-082 sube de S4 a S2: es prerrequisito de ADR-0035. La revisión senior de los ADR aprueba 0023, 0024, 0025, 0034 a 0037 y las enmiendas de 0029 y 0030 (`adr-review-2026-12.md`). |
| 1.59 | 2026-12-12 | Se paga TD-082 (TD-R90): el barrido iterativo ya existía; se midió el *recall* con filtros restrictivos (página completa, 0,89 a 1,00) y se registraron los parámetros. |
| 1.60 | 2026-12-12 | Se registra TD-092: el paso del empleador actual deja la jornada y la relación del puesto (D50) para después. |

## 9. Plantilla de ficha

```markdown
#### TD-NNN — Título en una línea

**Tipo** · **S? Nombre** · esfuerzo **?** · confianza **?** · **Estado**

- **Evidencia:** qué se observó y dónde (archivo, consulta, medición).
- **Interés (qué cuesta no pagarla):** a quién y cuánto afecta, y cómo crece.
- **Disparador:** el hito o la fecha desde la cual deja de ser aceptable.
- **Remediación propuesta:** el arreglo y sus alternativas.
- **Criterio de cierre:** una comprobación verificable (prueba, métrica o decisión registrada).
- **Referencias:** ADR, TDD o PR.
```

Al cerrarla se mueve a §6 con la fecha, el PR y una frase de cómo se resolvió. Al aceptarla se mueve a §7 con motivo, fecha de revisión y condición de salida.
