# ADR-0025: IA responsable: equidad medida, minimización, supervisión humana y uso del LLM externo
## Sistema Inteligente de Análisis de Compatibilidad CV-Vacante con CRM de Postulaciones

| Campo | Valor |
|---|---|
| **Estado** | ✅ Aprobado con condiciones — 11-dic-2026, a solicitud del responsable del proyecto, tras la revisión técnica senior del 11-dic-2026 (asistida por IA, mismo mecanismo que los ADR-0017, 0019 y 0030; informe en `docs/03-architecture/adr-review-2026-12.md`). **Condiciones:** ampliar el contrafactual (institución y brecha de empleo) antes de cualquier piloto con personas, y tener el contrato de retención cero antes de usar un LLM externo con datos de usuarios reales |
| **Versión** | 1.0 |
| **Fecha** | Diciembre 2026 |
| **Documento relacionado** | `architecture-review-2026-11/04-seguridad-cumplimiento-calidad-riesgos.md` §4 (controles 1 a 7), ADR-0004, ADR-0017, ADR-0018, ADR-0030, ADR-0035, ADR-0036, ADR-0037, BR-MATCH-01 a 11, `senior-code-review-2026-12.md` (diferenciador 2), `scripts/eval/README.md`, TD-037 |

---

## Contexto

Reclutamiento y selección es un caso de **alto riesgo** en el AI Act de la UE (Anexo III) y la lista de Colorado y Nueva York lo regulan; Guatemala no tiene una ley vigente y el proyecto diseña a un estándar tipo GDPR (decisión del proyecto). Parte de los controles ya existen sin estar escritos como decisión: el puntaje **explicable** (BR-MATCH-02), la versión de algoritmo (BR-MATCH-04), la redacción de PII antes de los *embeddings*, el arnés de equidad en cada PR y el puntaje marcado «preliminar». Falta **fijarlos**, porque el descubrimiento con identidad (ADR-0035), las notas (ADR-0036) y la lectura del CV (ADR-0037) añaden más datos y más tentaciones de usar IA sobre personas.

## Decisión

### 1. El sistema ordena, nunca decide

Ningún estado de rechazo, ninguna exclusión ni ninguna acción adversa sobre una persona es **automática** a partir del puntaje o de un modelo. Toda decisión adversa pasa por un humano (el reclutador), que la ve con la explicación. El puntaje se presenta como orientación y **preliminar** mientras no esté calibrado (ADR-0030, TD-037); nunca como probabilidad ni como medida de precisión.

### 2. Atributos protegidos y datos que no entran al modelo

No entran al puntaje ni a los *embeddings*: nombre, contacto, foto, edad, género, estado civil, nacionalidad, religión, salud ni ningún otro atributo protegido; el catálogo de elegibilidad ya los excluye (BR-ELIG). Tampoco entran **los mensajes** (ADR-0034, D47) ni **las notas de perfil** (ADR-0036): serían una vía de sesgo imposible de medir. El texto libre del perfil se redacta de PII antes de embeberse (ADR-0017).

### 3. Equidad medida, no declarada

- Cada PR corre el contrafactual **sin modelo** (nombre y contacto): exige que el texto canónico y el puntaje de dos perfiles que solo difieren en eso sean **idénticos** (diferencia cero, no un umbral); el arnés nocturno con el modelo real mide el delta medio. Se **amplía** a institución de estudio y a brecha de empleo.
- Se publica en el capítulo de resultados la tabla de deltas con intervalos de confianza, y la métrica de **razón de impacto** (referencia de la Ley Local 144 de Nueva York) cuando haya datos con subgrupos declarados voluntariamente. Mientras el puntaje no esté calibrado (TD-037), los deltas se reportan **como preliminares** y no se usan para afirmar equidad.
- No se fabrican etiquetas sintéticas para calibrar ni para «demostrar» equidad.

### 4. Documentación del sistema

Una **ficha del modelo** y una **hoja de datos del conjunto** del matching (propósito, límites, métricas por subgrupo, versiones de algoritmo y de modelo de *embeddings*, qué datos usa y cuáles no) se producen **al cerrar la calibración** (TD-037) y se versionan junto al `algorithm_version`. Mientras tanto, el documento válido es `tdd/matching-module.md` y este ADR.

### 5. Derechos de la persona

Explicación del puntaje a candidato y reclutador (ya construida), exportación de sus datos (REQ-C-05), corrección de lo declarado y borrado por anonimización (BR-DATA-04 a 06). **Excepción acordada por el responsable:** las notas generales de reclutadores no las ve el candidato (ADR-0036 §5); la revisión legal (TD-052) debe confirmarlo antes de encender esa función.

### 6. Uso de un LLM externo (Claude API)

Es la excepción, no el camino por omisión (ADR-0004): solo para casos selectivos de alto valor y **nunca con datos personales identificables**. Reglas: (a) detrás de una bandera apagada por omisión; (b) el texto se redacta de PII antes de salir; (c) sin retención de datos por parte del proveedor, **acordada por contrato** antes de usarlo con datos de usuarios reales; (d) cada llamada registra versión del modelo, finalidad y tamaño, nunca el contenido; (e) el resultado nunca decide por sí solo. Hoy **no se usa** para nada que toque a una persona.

### 7. Anti-raspado

Con la identidad visible (ADR-0035) la base de candidatos es más valiosa para un raspador. Los controles de ADR-0029 y ADR-0035 §11 (verificación, cuota de perfiles únicos, límite de peticiones, auditoría de vistas, alertas de patrones atípicos, sin contacto ni foto) son parte de este ADR y se revisan con cada cambio de visibilidad.

### 8. Cuándo se revisa

Con cada cambio de modelo de *embeddings* (ADR-0018), de pesos o de reglas de visibilidad; y antes de un piloto con personas reales, que debe tener la revisión legal hecha (TD-052).

## Alternativas descartadas

| Alternativa | Por qué no |
|---|---|
| Declarar equidad sin medirla | Es lo que la tesis debe diferenciar: equidad medida en cada cambio |
| Dejar que el puntaje filtre automáticamente (corte por puntaje) | Convierte una orientación preliminar en una decisión adversa sin supervisión humana |
| Usar el LLM externo para resumir perfiles | Datos personales fuera del control del proyecto sin contrato de retención cero |
| Un comité de ética formal | Fuera del alcance de una tesis de un solo desarrollador; se sustituye por la revisión legal y este ADR |

## Consecuencias

- Un puñado de reglas que ya se cumplían pasan a ser **exigibles en revisión**: una función que use el puntaje para actuar sobre una persona se rechaza.
- El arnés de equidad se amplía (trabajo pequeño, parte del cierre de TD-037).
- La ficha del modelo y la hoja de datos son entregables de tesis que dependen de la calibración: se registran como parte de TD-037, no como deuda nueva.
