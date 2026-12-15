# Pruebas de carga
## Sistema Inteligente de Análisis de Compatibilidad CV-Vacante con CRM de Postulaciones

| Campo | Valor |
|---|---|
| **Estado** | 🟡 En revisión |
| **Versión** | 1.0 |
| **Fecha** | 2026-12-03 |
| **Documentos relacionados** | NFR & Quality Attributes, Test Strategy (§7), Technical Debt Register, ADR-0023, ADR-0026, ADR-0031 |

---

## 1. Propósito

Medir los requisitos de rendimiento y escala que dependen del volumen y de la concurrencia, y dejar un
instrumento que se repite igual en el servidor real (ADR-0026). Este documento resuelve la herramienta y
la frecuencia que `test-strategy.md` §7 dejaba pendientes, describe el procedimiento y guarda cada
resultado con su fecha y su máquina: una cifra sin la máquina en que se midió no sirve para comparar.

| Requisito | Objetivo | Escenario de k6 |
|---|---|---|
| NFR-PERF-01 | Puntaje visible en ≤ 2 s | `puntaje` (fragmento HTMX de la ficha) |
| NFR-PERF-02 | Pipeline de 200 postulaciones en ≤ 3 s | `pipeline` |
| NFR-PERF-04 | Sugeridos en ≤ 3 s sobre el conjunto descubrible | `sugeridos` |
| NFR-SCAL-01 | 100 personas a la vez sin degradación perceptible | 80 candidatos + 20 reclutadores |
| NFR-SCAL-02 | 10 000 perfiles y 1 000 vacantes activas | `seed.sql` |

La búsqueda y la ficha de una vacante no tienen un objetivo propio; se les exige el del puntaje (≤ 2 s),
porque forman parte del mismo recorrido del candidato.

**Fuera de alcance (y por qué):** NFR-PERF-03 (no existe todavía el generador de CV, Ola 3); NFR-PERF-05
(no existen las preguntas de postulación, Ola 2); NFR-PERF-07 (frescura con el modelo real) y la parte
semántica de la búsqueda con un modelo real (TD-029, TD-058), que necesitan hardware con AVX2.

## 2. Decisiones

- **Herramienta: k6**, en Docker con la imagen fijada `grafana/k6:1.3.0`. Los escenarios son JavaScript
  versionado junto al código, los umbrales de los requisitos se declaran en el propio script (la
  ejecución falla si no se cumplen) y no hace falta instalar nada más que Docker. Gatling se descartó
  porque añade un proyecto de Scala o Java con su propio ciclo de compilación para lo mismo; `ab` (el de
  Clavaris) solo mide una URL a la vez y no reproduce un recorrido con sesión.
- **Frecuencia: antes de cada versión que llegue a personas reales y tras un cambio que toque una consulta
  de los caminos medidos** (búsqueda, puntaje, pipeline, sugeridos). No corre en el CI: los ejecutores
  compartidos de GitHub no tienen recursos estables y una cifra de ahí no se puede comparar con otra.
- **Se navega la web, no la API.** Es lo que hace la cohorte de validación; la página incluye el render
  de Thymeleaf, que la API no tendría.
- **Ollama falso.** `fake-ollama.py` responde `POST /api/embed` con un vector determinista. El trabajador
  real de `matching` calcula y guarda los embeddings igual que en producción; lo único que no se mide es
  el modelo (sección 1).
- **Límite de peticiones apagado** (`JOBSEEKER_RATELIMIT_ENABLED=false`) durante la medición: todas las
  personas virtuales comparten dos cuentas y el límite por cuenta las frenaría. Se mide la capacidad, no
  la política de límites (ADR-0011).

## 3. Procedimiento

Siempre sobre una base **desechable**: `seed.sql` inserta miles de cuentas de prueba. Los archivos están
en [`load-testing/`](../../load-testing/README.md).

1. Levantar PostgreSQL 17 con pgvector y Redis vacíos, Clavaris, `fake-ollama.py` y JobSeeker apuntando a
   ellos con `OLLAMA_HOST`/`OLLAMA_PORT` del Ollama falso y el límite de peticiones apagado.
2. Iniciar sesión una vez con una cuenta de candidato y una de reclutador
   (`LOAD_TEST_PASSWORD=... load-testing/login.sh <correo>`): crea sus cuentas locales e imprime la cookie.
   Marcar al reclutador como verificado.
3. Sembrar: `psql -v profiles=10000 -v jobs=1000 -v applicants=200 -v recruiter=<id> -v candidate=<id>
   -f load-testing/seed.sql`. Imprime el identificador de la vacante del pipeline.
4. Esperar a que `matching_work_queue` quede vacía (los embeddings los calcula el trabajador real).
5. Abrir una vez el puntaje de la candidata en cualquier vacante (guarda un desglose real) y ejecutar
   `seed-pipeline-scores.sql` con `-v pipeline=<id>`.
6. Dejar en `load-testing/results/jobs.txt` unas 300 vacantes publicadas, una por línea, y ejecutar
   `CANDIDATE_SESSION=... RECRUITER_SESSION=... PIPELINE_JOB=... load-testing/run.sh`.
   `PEAK_CANDIDATES`, `RECRUITERS` y `HOLD` cambian la carga (por defecto 80, 20 y 3 minutos).

Cada persona virtual piensa entre páginas (1 a 5 s), como una persona: 100 personas virtuales no son 100
peticiones simultáneas, son unas 30 peticiones por segundo.

## 4. Resultados

### 4.1 VM de desarrollo, 2026-12-03 (antes de TD-R68)

**Máquina:** VM de 3 núcleos sin AVX, 9 GB de RAM, con escritorio gráfico. k6, PostgreSQL (configuración por
defecto de la imagen, `shared_buffers` 128 MB), Redis, Clavaris y JobSeeker (JVM con `-Xmx1g`) comparten
los 3 núcleos. **Es una cota inferior:** el generador de carga le quita CPU a lo que mide.

**Datos:** 10 001 perfiles descubribles, 1 001 vacantes publicadas, un pipeline de 200 postulaciones con
su puntaje. Calcular los embeddings con el Ollama falso: 1 001 vacantes en 46 s (~22 por segundo) y 10 001
perfiles en 550 s (~18 por segundo). Es el costo del trabajador sin el modelo, no el del modelo.

p95 en milisegundos; ningún error en ninguna ejecución.

| Escenario | Objetivo | 50 personas | 100 personas |
|---|---|---|---|
| Búsqueda | ≤ 2 000 | 391 | **2 260** ✗ |
| Ficha | ≤ 2 000 | 122 | 1 450 |
| Puntaje (NFR-PERF-01) | ≤ 2 000 | 202 | 1 730 |
| Pipeline de 200 (NFR-PERF-02) | ≤ 3 000 | 322 | 2 470 |
| Sugeridos (NFR-PERF-04) | ≤ 3 000 | 995 | **3 730** ✗ |
| Peticiones por segundo | — | 18,5 | 29,6 |
| CPU libre en la meseta | — | ~40 % | ~4 % |

**Lectura.**

- **A 50 personas todo cumple con holgura y queda CPU libre.**
- **A 100 personas la máquina se satura:** la CPU libre baja a ~4 % y todos los tiempos suben juntos, que
  es la firma de falta de CPU y no de un bloqueo. Dos objetivos no se cumplen.
- **La saturación no basta para declarar NFR-SCAL-01 incumplido en producción:** el generador comparte la
  máquina y una repetición corta a 100 personas dio p95 parecidos (búsqueda 1 910–2 120 ms, sugeridos
  3 490–3 540 ms).
- **Sí basta para no declararlo cumplido.** Se repite en el servidor real (TD-063).
- La causa principal resultó ser un plan de consulta, no solo la CPU: ver el hallazgo y §4.2.

**Dónde se va el tiempo** (`pg_stat_statements` durante una ejecución de 1 minuto a 100 personas):

| Consulta | Llamadas | Media | Tiempo total |
|---|---|---|---|
| Recuperación vectorial de perfiles (sugeridos) | 232 | 765 ms | 177 s |
| Búsqueda de texto de vacantes (ADR-0023) | 1 176 | 149 ms | 175 s |
| Vecinos de la consulta en vacantes (búsqueda) | 1 176 | 46 ms | 54 s |
| Perfiles ya vistos por el reclutador (cuota) | 232 | 32 ms | 8 s |

**Hallazgo: la recuperación de los sugeridos no usa el índice HNSW con el volumen de NFR-SCAL-02 (TD-062, resuelta como TD-R68).**

- **Qué hace:** `nearestDiscoverable` fija `hnsw.ef_search` en el tope de recuperación (200). Con ese
  valor el planificador estima el índice más caro que recorrer la tabla. Recorre las 10 000 filas y
  calcula cada distancia coseno: 48–83 ms en vacío y 765 ms de media bajo carga.
- **Con el índice:** con `ef_search = 100`, o con `ef_search = 400`, la misma consulta usa el índice y
  tarda 2–4 ms.
- **Por qué cambia:** la estimación de costo de pgvector 0.8.7 no es monótona en `ef_search`. Con
  10 000 perfiles usa el índice con 40–100 y 250–400, y recorre la tabla con 150–201 y con 1 000. Con
  otro volumen el plan puede cambiar solo, así que fijar otro valor no lo arregla.
- **La búsqueda tenía el defecto contrario, latente:** con 1 000 vacantes recorría la tabla (exacto). Si
  el planificador hubiera elegido el índice, sin escaneo iterativo ni `ef_search` habría devuelto 40
  vacantes de las 100 pedidas, sin avisar.

**Limitaciones de esta medición.**

- Todas las personas virtuales usan la misma cuenta de candidato y la misma de reclutador. Para los
  sugeridos es pesimista: la cuota de perfiles vistos toma un candado por reclutador
  (`pg_advisory_xact_lock`, 14 ms de media) y aquí 20 personas compiten por el mismo.
- El Ollama falso devuelve vectores sin semántica. El costo de la consulta es el mismo, pero el orden y
  el recall no significan nada.

### 4.2 VM de desarrollo, 2026-12-03 (después de TD-R68)

**Corrección.** Las dos consultas de vecinos (`nearestDiscoverable` y `nearestPublished`) toman siempre
el índice:
- `enable_sort = off` local a la transacción: ningún plan que ordene compite con el HNSW, que ya entrega
  el orden; el ajuste se restaura en cuanto termina la consulta.
- El escaneo iterativo y `ef_search` no menor que lo pedido, también en la búsqueda.
- Una transacción propia del adaptador cuando el llamador no la tiene (la búsqueda espera al modelo y no
  la abre), porque `set_config(.., true)` no dura fuera de una.

**Recall** (`RetrievalRecallMeasurementTest`, corpus sintético con geometría de embeddings reales,
10 000 perfiles, un 30 % de otro modelo y un 20 % ocultos):
- Recall@50 = 1,0.
- Recall@200 (el tope de los sugeridos) = 0,969, igual con `ef_search` 200 que con 400. El recorrido de
  antes era exacto (1,0) por accidente: unos 6 de los 200 recuperados cambian, y el orden final lo da el
  puntaje completo de la etapa 2, no la distancia.

**Carga.** Misma máquina, mismos datos y misma carga que en §4.1. p95 en milisegundos; ningún error.

| Escenario | Objetivo | Antes, 100 personas | Después, 100 personas |
|---|---|---|---|
| Búsqueda | ≤ 2 000 | 2 260 ✗ | 1 010 |
| Ficha | ≤ 2 000 | 1 450 | 535 |
| Puntaje (NFR-PERF-01) | ≤ 2 000 | 1 730 | 618 |
| Pipeline de 200 (NFR-PERF-02) | ≤ 3 000 | 2 470 | 1 690 |
| Sugeridos (NFR-PERF-04) | ≤ 3 000 | 3 730 ✗ | 1 610 |
| Peticiones por segundo | — | 29,6 | 31,2 |

**Lectura.**

- **Todos los objetivos se cumplen a 100 personas.**
- **Lo que más pesa ahora es la búsqueda de texto de vacantes** (ADR-0023): 123 ms de media bajo carga.
  La recuperación de los sugeridos baja de 765 a 22 ms, y la de la búsqueda de 46 a 10 ms.
- **Los máximos de ~19 s son una pausa de la VM, no de la aplicación:** el registro del sistema marca un
  salto de reloj de 23 s durante la ejecución, y el pico aparece a la vez en todos los escenarios.
- **La CPU sigue casi agotada** (5–9 % libre en la meseta), con k6 en la misma máquina. NFR-SCAL-01 se
  confirma en el servidor real (TD-063).
- **Repetición con el código final** (la restauración de `enable_sort` pasó de leer `pg_settings`, ~6 ms
  por llamada, a `SET LOCAL .. TO DEFAULT`): todos los objetivos se cumplen otra vez, sin errores
  (p95: búsqueda 1 110, ficha 675, puntaje 710, pipeline 2 520 y sugeridos 2 680 ms). Esa ejecución
  tuvo dos pausas de la VM, con picos de 28 s en todos los escenarios a la vez, que suben los p95; la
  restauración ya no aparece entre las consultas costosas.

## 5. Historial

| Versión | Fecha | Cambio |
|---|---|---|
| 1.0 | 2026-12-03 | Primera versión: k6, procedimiento y la medición en la VM de desarrollo. TD-062 se halla y se resuelve (TD-R68, §4.2); entra TD-063. |

## 5. Exclusiones del descubrimiento con identidad

`seed.sql` siembra la empresa del reclutador de la prueba y sus exclusiones (5 % de los perfiles trabaja en ella, 5 % la excluyó y el reclutador excluyó a 200). Rigen con la bandera `talent-discovery-identity` encendida para el reclutador: hay que encenderla antes de ejecutar k6. **Aún no se ha ejecutado k6 con ellas**; el costo se midió por partes (`tdd/matching-module.md` §17).

