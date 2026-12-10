# Revisión técnica completa — diciembre de 2026

| Campo | Valor |
|---|---|
| **Estado** | 🟡 En revisión |
| **Versión** | 1.0 |
| **Fecha** | 9 de diciembre de 2026 |
| **Alcance** | `main` en `f42a450`: código, plantillas, migraciones, CI, compose |
| **Relacionados** | `docs/04-security/security-audit-2026-12.md`, `technical-debt-register.md` (TD-066 a TD-082), `load-testing.md` |

## 1. Veredicto

La base es **sobresaliente para un proyecto de un solo desarrollador**: la arquitectura se hace cumplir con ArchUnit, el SQL es parametrizado y probado contra PostgreSQL real, la bandeja transaccional tiene candados con vallado (*fencing*), y la cobertura ronda el 93 %. No hay un defecto que obligue a parar. La deuda que sí hay se concentra en **lo que cambia cuando el sistema sale de una máquina de desarrollo**: concurrencia entre instancias, resiliencia ante dependencias lentas y endurecimiento del despliegue.

**Límites de esta revisión.** No se leyeron las 49 000 líneas una por una. Se hizo un inventario completo, escaneos de patrones sobre todo el árbol, lectura a fondo de los puntos de mayor riesgo y revisión de la plantilla de las 59 páginas. Los hallazgos de rendimiento son **de lectura**, salvo los marcados «medida»; ninguno se midió con carga, y el sitio donde importa (servidor real con Supabase) aún no existe (TD-063).

## 2. Métricas medidas

| Métrica | Valor |
|---|---|
| Pruebas | 432 clases, 56 de integración |
| Duración del CI del backend | 5 a 7 minutos |
| JAR ejecutable | 66 MB |
| Métodos de más de 60 líneas | 5 (el mayor, 83) |
| Clases de más de 500 líneas | 6 (TD-077) |
| Tareas programadas | 10, solo 2 con candado de base (TD-072) |
| Claves foráneas sin índice líder | 10 de 49 (TD-076; ✅ pagado el 10-dic-2026: la prueba halló 11, cuatro indexadas y siete con razón escrita) |
| Posibles N+1 por heurística | 2, ambos descartados al leerlos (la lectura ya es por lote) |
| Pruebas basadas en propiedades | no se encontró una biblioteca dedicada; el control C3 se prueba con casos enumerados |

## 3. Concurrencia y cuellos de botella

Ordenados por el impacto que espero, no por facilidad.

### 3.1 Resolución del actor en cada petición (TD-073 ✅, TD-R77)
`ActorFilter` ejecuta una transacción de lectura por petición autenticada, y `LegalAcceptanceFilter` otra consulta más. Con el pooler de Supabase en modo transacción y un pool por defecto, es el primer punto que compite por conexiones. **Mejora:** caché de 5 a 10 segundos (Caffeine) invalidada por los eventos de capacidad y de borrado de cuenta; documentar la obsolescencia máxima aceptada en ADR-0020. Es el cambio de mejor relación impacto/coste.

### 3.2 Hilos sin mamparos (TD-074 ✅, TD-R78)
Tomcat usa hilos de plataforma y una subida sostiene su hilo hasta 30 s esperando a ClamAV. Dos caminos, que se pueden combinar: hilos virtuales (`spring.threads.virtual.enabled`) con el pool de Hikari como límite real, o un semáforo por dependencia con 503 inmediato al llenarse. Los hilos virtuales no resuelven por sí solos el agotamiento del pool de conexiones, por eso el mamparo sigue haciendo falta.

### 3.3 Embeddings de uno en uno
`OllamaEmbeddingClient` envía **un texto por petición** (`body.put("input", text.value())`), aunque `/api/embed` admite un arreglo. En CPU sin AVX (la VM de desarrollo) el cuello es el modelo, no la red, así que el beneficio es incierto; en el servidor real puede reducir la latencia de las ráfagas (migración de `CODE_VERSION`, importación de ESCO). **Mejora:** medirlo con lotes de 8 a 32 en la máquina de TD-029 antes de decidir. No lo registré como deuda porque no hay evidencia de que duela.

### 3.4 Bandeja bajo ráfaga (TD-081)
Lote de 50 y un bloqueo global por pasada. Correcto y simple hoy; hipótesis de coste proporcional a la cola pendiente. **Mejora:** medir con 50 000 pendientes antes de tocar nada.

### 3.5 Varias instancias (TD-072)
Ocho de los diez trabajos programados no tienen candado. Un envoltorio común con `pg_try_advisory_lock` los cubre a todos con un solo cambio y una prueba de dos contextos.

### 3.6 Banderas (TD-075), límite de tasa (TD-068), índices (TD-076)
Cambios pequeños y localizados; ver sus fichas.

### 3.7 Lo que está bien y no hay que tocar
- Recuperación vectorial por HNSW con `ef_search` acotado y `enable_sort = off` local a la transacción (TD-R68); la prueba de carga la mide dentro del objetivo con 10 000 perfiles.
- Lecturas por lotes (`unnest`, `findAll(ids)`) en las pantallas de listas; los dos candidatos a N+1 resultaron ser por lote.
- Tiempos de espera en todos los clientes, reintentos con tope y cola de correo/embeddings con ordenación por agregado.

## 4. Calidad del código

| Punto | Observación | Acción |
|---|---|---|
| Tamaño de clases | Seis clases entre 500 y 680 líneas, casi todas de cableado o de repositorios con muchas consultas | TD-077 |
| Supresiones | 28 de PMD (24 son `AvoidCatchingGenericException`), 5 `NOSONAR`, 42 `squawk-ignore` | Revisar en TD-070 que cada una conserve su razón |
| Análisis estático | PMD solo `errorprone` | TD-070 ✅ (TD-R79: PMD ampliado, SpotBugs y FindSecBugs) |
| Mutación | PIT existe pero manual | TD-070 ✅ (semanal en el CI) |
| Plantillas | 59 páginas completas, 5 con fragmentos | TD-078 |
| Registros | Sin PII por convención, pero sin red de seguridad | TD-069 ✅ |

## 5. Puntos de mejora (más allá de la deuda)

1. **Presupuestos de rendimiento en el CI.** Ejecutar un k6 corto (30 s, 20 usuarios) contra el compose en cada fusión a `main` y fallar si el p95 empeora más de un 20 % respecto de la línea base guardada. La infraestructura (`load-testing/`) ya existe; falta automatizarla.
2. **Objetivos de nivel de servicio (SLO) con alertas por consumo de presupuesto de error.** Hay Prometheus y Alertmanager; definir 3 SLO (disponibilidad de `/app`, p95 de búsqueda, frescura del puntaje ≤ 120 s de ADR-0017) y alertas de quema rápida y lenta.
3. **Cuarentena de pruebas inestables.** Las pruebas de tiempo fallan con los congelamientos de la VM (ver memoria del proyecto). Etiquetarlas y reintentarlas una vez en el CI, con contador, para distinguir inestabilidad real de regresiones.
4. **Pruebas basadas en propiedades** (jqwik) para el agregador de puntaje: el control C3 («declarar un dato nunca baja el puntaje») es exactamente una propiedad.
5. **Presupuesto de dependencias.** 33 declaraciones en `app`; un informe mensual de `mvn dependency:analyze` evita que crezca sin revisión.
6. **Guía de operación (*runbook*) por alerta.** Cada regla de Alertmanager debería enlazar a un párrafo de qué mirar y qué hacer; hoy el conocimiento está en los ADR.

## 6. Puntos diferenciadores

Lo que distingue al proyecto, y cómo reforzarlo. Están ordenados por valor para la tesis y para el producto.

| # | Diferenciador | Estado actual | Siguiente paso concreto |
|---|---|---|---|
| 1 | **Puntaje explicable y auditable** (BR-MATCH-02/04) con versión de algoritmo | Construido; marcado como preliminar | Cerrar la calibración (TD-037) y publicar la curva de calibración y el *recall* en el capítulo de resultados |
| 2 | **Equidad medida, no declarada** | El arnés ya mide el contrafactual de nombre y contacto en cada PR | Añadir contrafactuales de institución de estudio y de brecha de empleo, y publicar la tabla de deltas con intervalos de confianza; ADR-0025 de IA responsable |
| 3 | **Privacidad por diseño** | Exportación, borrado con cascada, redacción de PII antes de embeddings | Una página pública «qué sabemos de ti y por qué» que enlace cada dato con su regla (BR-DATA) y su retención (TD-080) |
| 4 | **Cadena de suministro verificable** | Trivy y acciones fijadas por SHA | SBOM (hecho, TD-R74), firma de imagen y atestación de procedencia (TD-083): casi ningún proyecto de tesis lo tiene |
| 5 | **Ingeniería medida con mutación** | Cobertura 93 % | Publicar el puntaje de mutación por módulo (TD-070): demuestra que las pruebas detectan fallos, no solo que pasan |
| 6 | **Seguridad como código** | Reglas ArchUnit y escaneos | La prueba del CI que exige RLS en toda tabla nueva (TD-066), análogo a la regla de `squawk` para migraciones |
| 7 | **Observabilidad con SLO** | Prometheus y Grafana versionados | Los SLO y las alertas de quema del §5 |
| 8 | **Accesibilidad verificable** | Páginas semánticas parciales | axe en el CI y un informe WCAG 2.2 AA como parte del SUS (TD-078) |
| 9 | **Caos controlado** | Tiempos de espera definidos | Toxiproxy en el CI nocturno (TD-074): «sobrevivimos a ClamAV lento» como resultado medible |

## 7. Hoja de ruta propuesta

| Momento | Paquete | Deudas |
|---|---|---|
| Antes de crear Supabase | Seguridad de base de datos | TD-066 |
| Antes del primer despliegue | Endurecimiento y cadena de suministro | ~~TD-067, TD-071, TD-079~~ pagados el 9-dic-2026; TD-084 también (TD-R83); queda TD-083 |
| Antes de usuarios reales | Resiliencia y observabilidad | TD-068, TD-069, TD-074, TD-070, TD-073 |
| Con la segunda instancia | Concurrencia | TD-072, TD-081 |
| Con tráfico real | Datos y rendimiento | ~~TD-076, TD-080, TD-075~~ pagados el 10-dic-2026 (TD-R84 a TD-R86); queda TD-082 |
| Después de la Ola 3 | Páginas y estructura | TD-077, TD-078 |

## 8. Historial de cambios

| Versión | Fecha | Cambio |
|---|---|---|
| 1.0 | 2026-12-09 | Primera revisión completa. |
