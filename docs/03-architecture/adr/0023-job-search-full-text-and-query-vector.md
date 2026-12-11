# ADR-0023: Búsqueda de vacantes: texto completo en español y vector de la consulta, en PostgreSQL
## Sistema Inteligente de Análisis de Compatibilidad CV-Vacante con CRM de Postulaciones

| Campo | Valor |
|---|---|
| **Estado** | ✅ Aprobado — 11-dic-2026, a solicitud del responsable del proyecto, tras la revisión técnica senior del 11-dic-2026 (asistida por IA, mismo mecanismo que los ADR-0017, 0019 y 0030; informe en `docs/03-architecture/adr-review-2026-12.md`). Ya estaba construido (PR #87). **Condición:** calibrar el umbral de trigramas y la similitud mínima con Ollama real antes de afirmar el p95 híbrido (TD-058, TD-029) |
| **Versión** | 1.0 |
| **Fecha** | 30-nov-2026 |
| **Documento relacionado** | REQ-P-03, NFR-PERF-08, `02-hld-system-design.md` §5.1, ADR-0002, ADR-0011, ADR-0018, ADR-0027, ADR-0032, BR-JOB-11, BR-ACCT-05, BR-MATCH-10, `tdd/job-module.md` §10.5 |

---

## Contexto

El candidato solo podía recorrer el listado general de vacantes. REQ-P-03 pide buscar por texto en español, tolerando errores de tipeo y fusionando el resultado con la cercanía vectorial, con p95 ≤ 1.5 s para 1 000 vacantes (NFR-PERF-08).

La parte vectorial obliga a calcular el vector de lo que se escribe, en Ollama y mientras la persona espera. Esa latencia **no está medida** (TD-029): en la máquina de desarrollo, sin AVX2, un texto corto tarda segundos.

## Decisiones

1. **Sin motor nuevo:** todo en PostgreSQL. Elasticsearch y OpenSearch se descartan por su costo operativo a la escala declarada (10³ vacantes).
2. **Texto completo:** una columna generada `search_document` en `job_postings` (título con peso A, descripción con peso C) con la configuración `spanish`. Las habilidades pedidas se suman en la consulta con peso B. La consulta se interpreta con `websearch_to_tsquery`, que admite comillas, `OR` y `-` y nunca da error de sintaxis.
3. **Sin distinguir acentos:** el texto y la consulta pasan por `translate(...)`, que es parte de PostgreSQL. No se usa `unaccent` ni una configuración propia: la columna generada exigiría crearlas antes de las migraciones de `job` en cada base, incluidas las de las pruebas de todos los módulos que la usan.
4. **Errores de tipeo:** `word_similarity` de `pg_trgm` sobre el título, con un umbral configurable.
5. **Vector de la consulta:** `job` declara el puerto `JobSemanticRankingPort` y `matching` lo implementa (así no hay ciclo entre módulos). La consulta pasa por la redacción de datos personales (ADR-0017) y lleva la instrucción de consulta que recomienda el modelo; esa instrucción **no** cambia los vectores guardados ni la `algorithm_version`. Los vecinos se toman de las vacantes publicadas, con una similitud mínima configurable.
6. **Fusión por rango recíproco (RRF)** en la misma consulta SQL: `Σ 1/(k + posición)`, con `k = 60`. Visibilidad y filtros se aplican en SQL a las dos listas; nunca se recorta en memoria. Las cerradas van detrás de las publicadas.
7. **La búsqueda nunca depende de Ollama:** límite de tiempo corto (800 ms), como mucho dos consultas a la vez, una pausa de 30 s tras un fallo y una memoria pequeña de vectores de consulta. Si no hay vector, se responde solo por texto y la respuesta dice `semantic: false`.
8. **El puntaje de compatibilidad no ordena la búsqueda.** La relevancia habla de lo que se escribió; el puntaje se ve en cada vacante.
9. **Límite de tasa propio** (`search`), porque cada búsqueda puede costar una llamada al modelo (ADR-0011).
10. **Filtros:** modalidad, país, salario mínimo (con moneda y periodo: montos en monedas distintas no se comparan, BR-MATCH-10) y solo abiertas. SQL constante con `(:x is null or …)` (ADR-0032).

## Medición (30-nov-2026)

La consulta SQL, sin el vector, con 1 000 vacantes publicadas de unos 5 100 caracteres y tres habilidades cada una, PostgreSQL 17 en la máquina de desarrollo, 25 repeticiones:

| Búsqueda | Resultados | p50 | p95 |
|---|---|---|---|
| Dos palabras que están en todas | 1 000 | 127 ms | 159 ms |
| Una palabra con error de tipeo | 1 000 | 124 ms | 166 ms |
| Nada coincide | 0 | 107 ms | 147 ms |
| Sin texto | 1 000 | 116 ms | 146 ms |

Con el límite de 800 ms del vector, el peor caso queda bajo 1.5 s. No se midió la página web completa ni Ollama.

## Alternativas consideradas

| Alternativa | Por qué se descarta |
|---|---|
| Fusionar con el vector del **perfil** del candidato | No llama a Ollama al buscar, pero la parte semántica habla de la persona y no de lo que busca |
| Solo texto | No cumple REQ-P-03 |
| Un motor de búsqueda aparte | Otro servicio que operar y mantener sincronizado |
| Índice GIN sobre `search_document` | A 10³ vacantes no hace falta y las habilidades se suman en la consulta. Se revisa al pasar de 10⁴ |

## Consecuencias y condiciones

- La similitud mínima y el umbral de trigramas son **valores iniciales sin calibrar** (TD-058).
- El p95 con Ollama real no está demostrado (TD-029, TD-058). Si el modelo no llega en 800 ms, la búsqueda funciona pero no es híbrida: la métrica `jobseeker_usecase_total{use_case="rank_jobs_by_query"}` lo delata.
- Una vacante cerrada solo aparece por texto: los vectores recuperados son de publicadas.
- La visibilidad por elegibilidad y por invitación (BR-ELIG-04, BR-VIS-08) **ya es otra condición de la misma consulta** (`EligibilitySql.VISIBLE_TO_VIEWER`, construida en la Ola 2). Las exclusiones de ADR-0035 entran de la misma forma.
