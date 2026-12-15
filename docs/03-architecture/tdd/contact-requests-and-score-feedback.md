# TDD — Solicitud de contacto a un sugerido y valoración del puntaje
## Sistema Inteligente de Análisis de Compatibilidad CV-Vacante con CRM de Postulaciones

| Campo | Valor |
|---|---|
| **Estado** | 🟡 En revisión — decisiones del responsable del 3-dic-2026 (§2) |
| **Versión** | 1.0 |
| **Fecha** | 3-dic-2026 |
| **Documentos relacionados** | REQ-C-07, REQ-R-13, BR-VIS-04, BR-VIS-10, BR-VIS-12, BR-VIS-13, BR-MATCH-06, BR-MATCH-11, BR-DATA-01, BR-TRACK-03, ADR-0016, ADR-0022, ADR-0029, TD-037, `threat-model-stride.md` §5 |

---

## 1. Qué cubre

1. **Solicitud de contacto (REQ-C-07):** el reclutador no ve el contacto de un sugerido que no ha postulado; le envía una solicitud que el candidato acepta o ignora.
2. **Valoración del puntaje (REQ-R-13):** útil o no útil, con un motivo, sobre un puntaje concreto.

## 2. Decisiones del responsable (3-dic-2026)

| Pregunta | Decisión |
|---|---|
| ¿Qué es aceptar una solicitud de contacto? | **Postular** a esa vacante, con sus reglas, igual que la invitación a candidatos anteriores (BR-VIS-10). Solo entonces el reclutador ve el contacto, dentro del proceso |
| ¿A quién se le puede enviar? | A quien el sistema le **mostró como sugerido** para esa vacante, que sigue descubrible, con el reclutador verificado. No se exige «abierto a trabajar» |
| ¿Quién valora y para qué? | **El reclutador** a sus sugeridos y **el candidato** su propio puntaje. La valoración no calibra: sirve para **elegir qué pares etiquetar** en el protocolo de 300 pares (TD-037) y para vigilar desacuerdos |

## 3. Solicitud de contacto

**Referencia sin identidad.** La tarjeta del sugerido está enmascarada: sin nombre, contacto ni cuenta. El reclutador la señala con la vacante y el identificador **opaco** del perfil (`candidateProfileId`), el mismo que ya devuelve la API de sugeridos. La cuenta del candidato nunca vuelve al reclutador.

**Quién comprueba qué:**

| Comprobación | Dónde |
|---|---|
| El reclutador está verificado (ADR-0029) | `matching`, caso de uso `resolvesuggestedcandidate` |
| Ese perfil se le **mostró** como sugerido para esa vacante dentro de la retención del registro (`profile_view_log`, 90 días) | ídem |
| El perfil sigue **descubrible** y tiene cuenta (no anonimizado) | ídem |
| La vacante está publicada, acepta postulaciones y la gestiona ese reclutador | `job`, `canContactFor` de `getrecontactscope` (sin exigir empresa) |
| No hay ya una invitación ni una postulación de ese candidato a esa vacante | `ats`, como en la invitación de recontacto |

Cualquier fallo de las cuatro primeras responde igual (`404`), sin confirmar nada de quien no corresponde. Un reclutador sin verificar o suspendido recibe `403`, como en los sugeridos. Una solicitud repetida recibe `409`.

**Qué se guarda.** Una fila en `recontact_invitations` con `origin = SUGGESTION`; las de recontacto llevan `RECONTACT`. Sigue habiendo **una sola invitación por candidato y vacante**, sea cual sea el origen.

**Qué ve el candidato.** El aviso `CONTACT_REQUEST` (categoría `INVITATIONS`, se puede apagar), que sale también por correo. La solicitud aparece en «Invitaciones» con su origen. Aceptar es postular (BR-VIS-10). Al aceptar, el reclutador recibe `INVITATION_ACCEPTED`.

**Al aceptar.** Para `SUGGESTION` se vuelve a comprobar `canContactFor`; para `RECONTACT`, la regla de empresa de siempre (`canInviteTo`).

**Superficies.** `POST /api/v1/ats/jobs/{jobId}/contact-requests` con `{"candidateProfileId"}`, y el botón «Solicitar contacto» en la tarjeta de cada sugerido (`POST /app/jobs/{id}/contact-requests`). Se audita `CONTACT_REQUESTED` con la vacante, sin datos personales.

**Cuota (BR-MSG-04 y 06, 14-dic-2026).** En una ventana móvil de 24 horas, un reclutador de empresa envía hasta 30 solicitudes, 5 de ellas a candidatos «No disponible»; un independiente verificado, hasta 10 y ninguna a «No disponible». Los valores están en `jobseeker.ats.contact-quota.*`. La cuota agotada es `429 QUOTA_EXCEEDED`; el independiente ante un «No disponible», `403 CONTACT_NOT_ALLOWED`. Se cuenta con un candado por reclutador, para que dos envíos simultáneos no usen el mismo cupo, y se guarda en la invitación si el candidato estaba «No disponible» al enviarla. La disponibilidad es la que `cv` deja ver a ese reclutador (BR-VIS-06). Las invitaciones a candidatos de procesos anteriores (BR-VIS-09) no consumen cuota.

## 4. Valoración del puntaje

**Tabla `match_feedback` (de `matching`):**
- **Columnas:** `candidate_profile_id`, `job_posting_id`, `rater_role` (`RECRUITER` o `CANDIDATE`), `rater_account_id`, `verdict` (`USEFUL` o `NOT_USEFUL`), `reason`, y el puntaje valorado: `overall`, `calibrated` y `algorithm_version`.
- **Fechas:** `created_at` y `updated_at`.
- **Clave:** el par y el lado. Cada lado tiene una valoración por par y la última gana.

**Motivo** (lista cerrada, la dimensión que el que valora cree que falla o acierta): `SKILLS`, `EXPERIENCE`, `EDUCATION`, `LOCATION_MODALITY`, `SALARY`, `LANGUAGES`, `OTHER`. Obligatorio con `NOT_USEFUL`, opcional con `USEFUL`. Sin texto libre: no hay dónde escribir un dato personal.

**Quién puede valorar qué:**
- **El reclutador:** un perfil que se le mostró como sugerido para su vacante, con las mismas comprobaciones de §3.
- **El candidato:** su propio puntaje con una vacante, si ya lo vio (el par existe en `compatibility_scores_current`).

Sin par guardado, `404`.

**Para qué se usa:** `GET /api/v1/admin/matching/feedback` (solo operadores; `404` a los demás) devuelve los pares valorados con su puntaje, versión, veredicto y motivo, sin cuentas, para **elegir qué pares etiquetar** (TD-037). Prioriza los desacuerdos: los dos lados opinan distinto, o «no útil» con un puntaje alto, o «útil» con uno bajo. **Nunca** se usa como etiqueta ni para calibrar: es una opinión sesgada por quien la da.

**Superficies:**
- `PUT /api/v1/matching/jobs/{jobId}/suggestions/{candidateProfileId}/feedback` (reclutador).
- `PUT /api/v1/matching/jobs/{jobId}/score/feedback` (candidato).
- Formularios en la tarjeta del sugerido y en la pantalla del puntaje. Son mínimos: la interfaz se rehace después.

**Datos personales:**
- Cada cuenta exporta las valoraciones que **dio**.
- La que un reclutador hizo sobre un candidato no se le muestra al candidato: es una evaluación interna, como el motivo de un descarte (BR-TRACK-03).
- Al anonimizar no se borra: solo hay identificadores y códigos.

## 5. Pruebas

| Qué | Cómo |
|---|---|
| Resolver un sugerido: mostrado, otra vacante, otro reclutador, fuera de la retención, ya no descubrible, sin verificar | Caso de uso con puertos falsos y el adaptador JDBC contra PostgreSQL 17 |
| La solicitud: crea la invitación con origen, avisa, audita, `409` si se repite, aceptar es postular | Caso de uso y de punta a punta por la API y la pantalla |
| Valoración: cada lado sobre lo suyo, motivo obligatorio con «no útil», la última gana, lista para operadores | Casos de uso y de punta a punta |
| Rutas nuevas: CSRF, actividad, exportación, propiedad de la tabla | Pruebas guardianas existentes |

## 6. Construido y probado (3-dic-2026)

| Qué | Dónde |
|---|---|
| `resolvesuggestedcandidate` y `JdbcSuggestionLookup` | `matching`; `ResolveSuggestedCandidateServiceTest`, `JdbcSuggestionLookupTest` |
| `requestcandidatecontact`, origen de la invitación (`V20261203110000__ats_add_invitation_origin`), aceptar según el origen | `ats`; `RecontactTest`, `JdbcInvitationRepositoryTest`, `ContactRequestScreenControllerTest` |
| `canContactFor` en `getrecontactscope` | `job`; `OrphanedPostingsTest` |
| `recordmatchfeedback`, `listmatchfeedback`, `match_feedback` (`V20261203120000__matching_create_match_feedback`) | `matching`; `MatchFeedbackServicesTest`, `JdbcMatchFeedbackStoreTest`, `MatchingScreenControllersTest` |
| De punta a punta por la API: pedir contacto, aceptar postulando, valorar ambos lados y la lista del operador | `ApplicationTrackingAndPipelineIntegrationTest` |

**Ajuste a una prueba anterior:** la tarjeta del sugerido en la pantalla tenía prohibido llevar identificadores. Ahora lleva el identificador **opaco** del perfil, el mismo que la API ya daba, para poder pedir contacto y valorar. La cuenta, el nombre y el contacto siguen fuera.

**Sin validar en el entorno local:** el entorno no tiene Ollama, así que no hay sugeridos ni puntajes reales con los que probar las pantallas. Las pruebas de punta a punta siembran lo que `matching` habría guardado.

