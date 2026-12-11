# ADR-0037: Lectura del CV: extracción local con confirmación de la persona
## Sistema Inteligente de Análisis de Compatibilidad CV-Vacante con CRM de Postulaciones

| Campo | Valor |
|---|---|
| **Estado** | ✅ Aprobado con condiciones — 11-dic-2026, a solicitud del responsable del proyecto, tras la revisión técnica senior del 11-dic-2026 (asistida por IA, mismo mecanismo que los ADR-0017, 0019 y 0030; informe en `docs/03-architecture/adr-review-2026-12.md`). **Condiciones:** medir la exactitud de la extracción con CV de prueba y con el modelo real antes de encender `cv-reading` (hardware con AVX2, TD-029); analizador de DOCX probado con archivos hostiles |
| **Versión** | 1.0 |
| **Fecha** | Diciembre 2026 |
| **Documento relacionado** | `tdd/wave-2-completion.md` §8, PRD §7.2, ADR-0006, ADR-0017, ADR-0018, ADR-0021, ADR-0025, `data-model.md` (`candidate_skills.source = PARSED_CONFIRMED`), BR-CAND-01, TD-044, TD-074 |

---

## Contexto

El PRD prometía «carga y estructuración de CV»: hoy solo se **sube** el archivo y la persona escribe su perfil a mano. El responsable movió la lectura automática a la Ola 3 (10-dic-2026) y pidió un ADR antes. Leer un CV es tratar un documento no confiable con datos personales: extraer texto es una superficie de ataque (archivos malformados, bombas de descompresión), estructurarlo con un modelo es una decisión de IA sobre una persona (ADR-0025) y el resultado puede equivocarse.

## Decisión

### 1. Extraer y estructurar **en local**

- **Texto:** con Apache PDFBox para PDF (ya es dependencia transitiva de `openhtmltopdf-pdfbox`; hoy solo se usa para generar) y, para DOCX, una lectura propia del `word/document.xml` dentro del ZIP con **límites duros** (tamaño descomprimido, número de entradas, profundidad) y un analizador XML con entidades externas desactivadas. Sin OCR en esta etapa: un PDF escaneado sin capa de texto se rechaza con un mensaje claro.
- **Estructura:** con el modelo local de **Ollama** (`llama3.2`, ADR-0004) pidiendo un JSON con un esquema cerrado (experiencias, formación, habilidades, idiomas). **Nunca** una API externa: el CV completo contiene datos personales y el ADR-0025 §6 lo prohíbe sin contrato. El nombre y el contacto se **redactan** antes del modelo y no se le piden: ya están en el perfil.

### 2. La persona confirma; el modelo sugiere

Nada se guarda por sí solo. La lectura produce **propuestas** que la persona revisa una por una, edita y acepta; lo aceptado entra con `source = PARSED_CONFIRMED` (valor que ya existe en la base). Lo propuesto vive solo en una tabla de propuestas con vencimiento corto (`cv_reading_proposals`, 24 horas, borrada al confirmar o descartar). Como contiene datos personales: lleva RLS, entra en la **exportación** de la persona mientras exista, se elimina con la anonimización y el texto extraído del documento **no se guarda** más allá del trabajo. El perfil actual **no se sobrescribe**: las propuestas se suman o la persona decide.

### 3. El CV es entrada no confiable

El texto extraído se trata como datos, no como instrucciones: el *prompt* lo delimita, el modelo **no tiene herramientas** ni acciones, y la salida se **valida contra el esquema** (tipos, longitudes, fechas válidas y no futuras, máximos por colección) antes de mostrarse. Una salida que no valida se descarta sin reintentos infinitos (un reintento). La inyección de instrucciones dentro de un CV no puede hacer nada más que producir una propuesta que la persona rechaza.

### 4. Límites y resiliencia

Tamaño y páginas máximos (5 MB ya acota el archivo; se añade un máximo de páginas), tiempo máximo por lectura, **mamparo** y cortacircuitos del modelo local como los de las dependencias que retienen hilos (TD-074), y una **cuota diaria por cuenta** (cada lectura cuesta CPU del modelo). El trabajo corre de forma asíncrona y la persona ve su estado; no retiene un hilo de petición. Usa **su propia tabla de trabajos** en `cv` (`cv_reading_jobs`, reclamo con `FOR UPDATE SKIP LOCKED`, un trabajo a la vez por cuenta, como el patrón del *outbox*, ADR-0016) y no la cola de `matching`. Se pide a Ollama una **salida estructurada con el esquema JSON** (`format`), no texto libre que haya que interpretar. Sin AVX2 la latencia no está medida (TD-029): el límite de tiempo y la cuota son configurables.

### 5. Precisión y equidad

Se mide la **exactitud de la extracción** contra un conjunto pequeño de CV de prueba escritos por el proyecto (sin datos reales) y se reporta en la tesis; no se afirma una precisión sin medirla. La lectura **no entra al puntaje por sí misma**: solo lo que la persona confirma, como cualquier dato declarado. Se prueba que un CV con el mismo contenido y distinto nombre o formato produce las mismas propuestas estructurales (contrafactual de ADR-0025).

### 6. Bandera

`cv-reading`, nacida `OFF` (ADR-0033). Apagada, la pantalla del CV sigue como hoy.

## Alternativas descartadas

| Alternativa | Por qué no |
|---|---|
| API externa de lectura de CV | Datos personales completos a un tercero, sin contrato ni presupuesto; ADR-0025 §6 |
| Guardar lo leído sin confirmar | Una equivocación del modelo se convertiría en un dato falso sobre una persona y entraría al puntaje |
| Apache POI para DOCX | Una dependencia grande con historial de vulnerabilidades por documentos malformados; la lectura mínima del XML con límites es más pequeña y revisable |
| OCR de PDF escaneados | Otra dependencia nativa y más latencia; se deja como mejora medida |
| Reglas y expresiones regulares sin modelo | Inviables para la variedad de formatos de CV; sí sirven para fechas y correos, que se validan en el esquema |

## Consecuencias

- Una dependencia más en uso real (PDFBox para leer) y un analizador de DOCX propio que hay que probar con archivos hostiles (bomba ZIP, XML con entidades, miles de entradas).
- La exactitud depende de `llama3.2` en español y de hardware que hoy no está medido (TD-029); el piloto debe medir antes de prometer.
- La función existe para quitar fricción, no para decidir: si la exactitud medida es mala se apaga la bandera sin perder nada.
