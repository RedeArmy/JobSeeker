# ADR-0036: Notas de perfil de reclutadores sobre candidatos
## Sistema Inteligente de Análisis de Compatibilidad CV-Vacante con CRM de Postulaciones

| Campo | Valor |
|---|---|
| **Estado** | ✅ Aprobado con condiciones — 11-dic-2026, a solicitud del responsable del proyecto, tras la revisión técnica senior del 11-dic-2026 (asistida por IA, mismo mecanismo que los ADR-0017, 0019 y 0030; informe en `docs/03-architecture/adr-review-2026-12.md`). **Condición dura, comprobada en código:** `profile-notes-general` no se puede encender sin `jobseeker.notes.legal-review-confirmed=true`, que solo se pone tras la revisión legal de que el candidato no vea las notas (TD-052) |
| **Versión** | 1.0 |
| **Fecha** | Diciembre 2026 |
| **Documento relacionado** | `tdd/direct-messaging-and-talent-discovery.md` (D12, D24, D30 a D38, D44, D45, D62), BR-NOTE-01 a 10, BR-TRACK-03, REQ-R-02, REQ-P-04, REQ-P-05, ADR-0029, ADR-0034, ADR-0035, TD-052 |

---

## Contexto

Un reclutador que evaluó a un candidato sabe cosas que el perfil no dice («declaró inglés C1 y en el proceso se determinó B1»). El responsable quiere que esa información circule entre reclutadores, y que el candidato **no la vea** (D35). Eso crea información sobre una persona, visible a otras empresas, que ella no puede ver, disputar ni corregir: es la decisión de mayor riesgo del paquete y por eso tiene su propio ADR. Las notas internas por postulación ya existen (`application_notes`, REQ-R-02, construidas el 10-dic-2026); esto es otra cosa: notas **fijadas al perfil** de la persona.

## Decisión

### 1. Dos clases de nota, dos modelos

| | Nota general (D31) | Nota interna (D38, D62) |
|---|---|---|
| Quién la ve | Reclutadores verificados de **cualquier** empresa que ya pueden ver ese perfil (las reglas de ADR-0035 siguen aplicando) | Solo la empresa del autor |
| Quién escribe | Un reclutador verificado que **procesó o evaluó** al candidato, de cualquier empresa (D32) | Cualquier reclutador verificado de la empresa |
| Se edita | **No.** Se corrige añadiendo otra (D34); el autor puede **retirar** la suya (D45) | Sí: los de la empresa la modifican y eliminan |
| Caduca | A los 90 días pasa a **«no actualizada»**, atenuada y con su fecha, sin ocultarse (D37) | No |
| Autor visible | Empresa y fecha, **no el nombre**; el operador siempre lo ve (D33) | Los colegas ven el nombre |
| Contenido | Hechos observados en un proceso, **sin opiniones ni datos protegidos**, hasta 500 caracteres (D44) | Libre, dentro del límite de la nota |

La nota **no modifica** el perfil: el candidato conserva lo que declaró (D34).

### 2. Quién cuenta como «procesó o evaluó»

Existe una postulación del candidato a una vacante de **la empresa del autor** gestionada por él, o un proceso que el reclutador tuvo con él (una entrevista registrada en el pipeline). `ats` expone un puerto `EvaluationHistoryPort` y `messaging`/`cv` no participan. Sin ese vínculo no se puede escribir una nota general; esto es la principal defensa contra el abuso (D32). Una invitación o un mensaje **no** bastan.

### 3. Modelo (`ats`)

Tabla `profile_notes`: `id`, `candidate_profile_id`, `author_account_id`, `author_company_id`, `scope` (`GENERAL`, `COMPANY`), `body`, `created_at`, `retracted_at`, `removed_at`/`removed_by` (moderación). Las generales se consideran **«no actualizadas»** al calcular a partir de `created_at` y el plazo configurable (`jobseeker.ats.notes.stale-after`, 90 días), no por un trabajo: no hay nada que procesar. Un candidato anonimizado pierde sus notas (BR-DATA-05, D37). Las generales y las internas viven juntas pero con índices y consultas distintos. Hasta 1 000 notas internas y 50 generales por candidato y empresa acotan el abuso. Va en `ats` porque nace de los procesos y reutiliza su autorización de empresa.

### 4. Moderación

- Cualquier reclutador puede **reportar** una nota general (REQ-P-05); un operador la **retira** (`removed_at`) y queda auditado (REQ-P-04). Un reclutador con notas retiradas reiteradamente se suspende por ADR-0029.
- La plantilla del formulario recuerda el límite de contenido (hechos, sin opiniones ni datos protegidos). **No se puede detectar automáticamente** un dato protegido en texto libre; la defensa es el reporte y la retirada, y esa limitación se documenta.

### 5. Lo que el candidato no ve y el riesgo que el responsable acepta

El candidato **no ve, no disputa y no corrige** las notas (D35, decisión suya). Consecuencias que se dejan escritas:

1. **Derecho de acceso.** Un estándar tipo GDPR (REQ-C-05) incluye acceder a los datos propios y corregirlos; una nota general es un dato sobre la persona que se le oculta. Hoy no hay ley de protección de datos vigente en Guatemala, y el responsable lo aceptó; **la revisión legal (TD-052) debe revisar esto antes de encender la bandera**.
2. Una nota falsa o sesgada puede costarle oportunidades sin que lo sepa. Mitigaciones parciales: solo quien evaluó escribe, se ve la empresa, caduca visualmente a los 90 días, se supera con una nota nueva y se reporta.
3. La nota **no entra al puntaje** ni a los *embeddings* (ADR-0017, ADR-0025): sería una vía de sesgo no medible.
4. El candidato recibe en su exportación (D24) sus mensajes pero **no** las notas; esto se escribe en la política de privacidad.

### 6. Bandera

`profile-notes` (internas) y `profile-notes-general`, ambas nacidas `OFF` (ADR-0033). Solo las generales tienen el riesgo del punto 5. **Control en código, no solo de proceso:** `profile-notes-general` **no se puede encender** mientras la propiedad `jobseeker.notes.legal-review-confirmed` no sea `true` (por omisión `false`; solo el responsable la cambia en el entorno, tras cerrar TD-052). Un operador que la ponga en `ON` o `PILOT` sin esa propiedad no obtiene la función y se registra un aviso al arrancar, igual que el puntaje preliminar (ADR-0030).

## Alternativas descartadas

| Alternativa | Por qué no |
|---|---|
| Que el candidato las vea y las dispute | Es la mitigación más fuerte, pero contradice la decisión D35 del responsable; se deja como la primera enmienda posible si la revisión legal lo exige |
| Notas editables | Perdería el historial que hace útil la corrección (D34) y permitiría reescribir una acusación |
| Que la nota ajuste el perfil del candidato | Confundiría lo declarado con lo observado; D34 lo prohíbe |
| Detección automática de contenido protegido | Texto libre en español, sin una base fiable; un falso negativo da una falsa seguridad |
| Notas con puntaje o etiquetas fijas («recomendable») | Un puntaje sobre personas hecho por reclutadores es el riesgo más alto de sesgo; se rechaza |

## Consecuencias

- La función más delicada del paquete; por eso va tras dos banderas y no se enciende para usuarios reales sin la revisión de TD-052.
- `ats` necesita el puerto de historial de evaluación y la vista de «notas de este candidato» dentro de la ficha que el reclutador ya puede ver.
- Se añade un tipo de denuncia `PROFILE_NOTE` y una pantalla de operador, reutilizando las de moderación (BR-MOD-01 a 05).
