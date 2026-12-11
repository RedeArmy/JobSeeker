# ADR-0034: Mensajería directa entre reclutador y candidato (módulo `messaging`)
## Sistema Inteligente de Análisis de Compatibilidad CV-Vacante con CRM de Postulaciones

| Campo | Valor |
|---|---|
| **Estado** | ✅ Aprobado con condiciones — 11-dic-2026, a solicitud del responsable del proyecto, tras la revisión técnica senior del 11-dic-2026 (asistida por IA, mismo mecanismo que los ADR-0017, 0019 y 0030; informe en `docs/03-architecture/adr-review-2026-12.md`). **Condiciones:** se construye después de ADR-0035 y de la verificación (D77); la bandera `direct-messaging` no se enciende para personas reales sin la revisión legal de la política de privacidad (TD-052) y una decisión sobre el cifrado de los mensajes (TD-091) |
| **Versión** | 1.0 |
| **Fecha** | Diciembre 2026 |
| **Documento relacionado** | `tdd/direct-messaging-and-talent-discovery.md` (D2, D15 a D17, D24 a D29, D36, D39, D46, D47, D59, D60), ADR-0001, ADR-0016, ADR-0022, ADR-0029, ADR-0033, ADR-0035, BR-MSG-01 a 16, amenazas T-M1 a T-M6 |

---

## Contexto

Hoy un reclutador solo puede pedir contacto a un sugerido (una solicitud sin texto, BR-VIS-12) y un candidato no puede escribir a nadie antes de postular. El responsable decidió (10-dic-2026) que ambos puedan escribirse: el reclutador contacta a un sugerido con un mensaje, y el candidato dispone de un botón «Mensaje directo» en la vacante. La tabla de módulos de ADR-0001 está cerrada, y la conversación no es una postulación ni un seguimiento (BR-FUP): es una relación entre dos personas que puede existir sin ninguna vacante. Esto abre superficies nuevas de abuso (acoso, spam, *phishing*, enumeración de perfiles) y un contenido que es dato personal en su forma más libre.

## Decisión

### 1. Un módulo propio, `messaging`

Contexto delimitado con su dominio, sus casos de uso y sus adaptadores, igual que los demás (ADR-0015). Depende de otros módulos **solo por adaptadores de `infrastructure.adapter`**: de `auth` (capacidades, verificación, empresa), de `cv` (identidad, exclusiones, empleador) y de `job` (la vacante y su interruptor). Se añade a las reglas ArchUnit. **No** vive en `ats`: una conversación no es una postulación y no debe heredar su pipeline ni su visibilidad.

### 2. Modelo

| Tabla | Para qué |
|---|---|
| `conversations` | Una por pareja `(candidate_account_id, recruiter_account_id)`, con `origin` (`RECRUITER_CONTACT` o `CANDIDATE_DIRECT`), `job_posting_id` opcional (de dónde surgió; D46), `state` (`PENDING`, `OPEN`, `READ_ONLY`), `last_seq`, `opened_at`, `frozen_until` (D39) y `created_at` |
| `messages` | `conversation_id`, `sender_account_id`, `body` (hasta 2 000 caracteres), `seq` y `created_at`; `unique (conversation_id, seq)`. Inmutables: no se editan. El `seq` sale de `update conversations set last_seq = last_seq + 1 returning last_seq` en la misma transacción que el `insert`, así dos mensajes simultáneos no repiten número |
| `conversation_participants` | Una fila por lado: `hidden_before_seq` (lo que ese lado eliminó, D60), `last_read_seq` y `blocked` (D28). Eliminar es ocultar para uno; la otra parte conserva la suya |

`unique (candidate_account_id, recruiter_account_id)` hace la unicidad exacta; crear es `insert ... on conflict do nothing` seguido de leer la existente, de modo que el reclutador que contacta y el candidato que escribe **a la vez** terminan en la misma conversación y el límite de «un mensaje antes de abrir» se aplica por cada lado sobre la fila real. Dos cuentas tienen **una sola conversación**: si el reclutador contacta y luego el candidato escribe desde la vacante, es la misma. `job_posting_id` solo registra el origen y desaparece del contexto si el reclutador deja la empresa. Toda tabla lleva RLS, como las demás (TD-066). Los mensajes **no se indexan** para búsqueda ni entran a ningún cálculo (D47).

### 3. Estados y quién puede escribir

| Estado | Quién escribe |
|---|---|
| `PENDING` | Solo quien abrió, **un mensaje** (D27 y D59). El otro lado aún no respondió |
| `OPEN` | Ambos, sin tope de mensajes. Se llega por la **respuesta del candidato** a un contacto del reclutador (D16), o porque el **reclutador acepta** el mensaje de un candidato (D15) |
| `READ_ONLY` | Nadie escribe: el reclutador perdió la verificación (D46) o hay un bloqueo |

Aceptar es **responder**: el reclutador no tiene un botón aparte, escribir en una conversación `PENDING` de candidato la abre. **Rechazar es no responder**: no hay un estado de rechazo y **el candidato no ve ninguna diferencia**, sigue como «enviado» y puede postular igual (D2, D66).

### 4. Quién puede contactar a quién

`messaging` **no reimplementa** las reglas de visibilidad: pregunta a un puerto `ContactEligibilityPort` (ADR-0035) si `(reclutador, candidato)` pueden iniciar contacto. El puerto aplica, en este orden y sin delatar cuál falló, las reglas 2 a 6 de §3 del TDD (exclusión de la cuenta, empleador actual, empresa excluida, exclusión personal del reclutador, proceso activo de la empresa). La respuesta negativa es siempre la misma (`404` hacia el candidato, y hacia el reclutador el perfil simplemente no aparece), **sin mensaje que explique** el motivo. Quien ya tiene una conversación abierta no se ve afectado por las exclusiones nuevas (D40, D56).

El reclutador debe ser `VERIFIED` por empresa o «Independiente verificado» (D43). Un independiente tiene cuota menor y no escribe a «No disponible» (D23). La cuota de perfiles únicos de ADR-0029 se mantiene.

### 5. Límites (configurables, `jobseeker.messaging.*`)

Candidato: un mensaje hasta que el reclutador abra y como máximo 10 conversaciones nuevas al día. Reclutador: 30 contactos nuevos al día, de ellos 5 a «No disponible»; independiente: 10 y ninguno a «No disponible». Se cuentan en la base, no solo en Redis, para que sobrevivan a un reinicio. Las rutas tienen su propio cubo de límite de peticiones (`messaging`, por cuenta) además de estas cuotas de negocio.

### 6. Contenido

Solo **las dos personas de la conversación** pueden leerla o escribir en ella; cualquier otra cuenta recibe `404`, sin distinguir entre «no existe» y «no es tuya». Solo texto y enlaces, sin adjuntos (D26). El texto se escapa siempre. Un enlace `http` o `https` se muestra como enlace con `rel="noopener noreferrer nofollow"` y **sin vista previa** (no hay petición desde el servidor, así que no hay SSRF); no se interpreta HTML ni Markdown. Sin copia en logs, métricas ni trazas (D47, BR-DATA-01): lo único que se registra es el identificador de la conversación y el resultado. Una longitud de 2 000 caracteres acota el abuso.

### 7. Privacidad y moderación

- **Nadie más lee una conversación** (D36): ni colegas de empresa, ni el respaldo, ni un operador, salvo una **reportada**.
- **Bloquear** es silencioso: el otro lado no se entera y su siguiente mensaje se acepta pero no se entrega. **Reportar** congela la conversación (`frozen_until` = 90 días, configurable, D39), la hace visible a un operador y crea una denuncia (REQ-P-05, nuevo tipo `CONVERSATION`). Leerla deja `CONVERSATION_READ_BY_OPERATOR` en `audit_log` (REQ-P-04).
- Un reclutador denunciado reiteradamente se suspende por el canal de ADR-0029.
- **Borrado físico:** eliminar es ocultar para uno (D60); cuando **los dos** lados ocultaron la conversación y no está congelada, un trabajo la borra físicamente, para no guardar indefinidamente lo que nadie ve. Una congelada nunca se borra antes de `frozen_until`.
- **Borrado de cuenta** (D25): se elimina la conversación para ambos por el *outbox* (ADR-0016), salvo las congeladas, que se borran al vencer el plazo aunque la cuenta ya no exista (D39). La política de privacidad lo dice (TD-052).
- **Exportación** (D24): el candidato recibe sus mensajes y no las notas internas de los reclutadores.

### 8. Entrega sin SPA (D29)

HTMX consulta cada **15 segundos y solo con la conversación abierta**; no hay conexiones largas ni *websockets* (un solo proceso, ADR-0001). Un mensaje nuevo genera un aviso dentro de la aplicación y, según sus preferencias, un correo por el *outbox* (ADR-0022) en una categoría propia `MESSAGES`, **sin el texto del mensaje** y agrupado mientras no se lea, como los avisos de postulación.

### 9. Bandera

`direct-messaging`, nacida `OFF` (ADR-0033), con piloto por cuenta. Apagada, ninguna ruta de `messaging` existe (`404`), la bandeja no aparece y el botón de la vacante no se muestra. El interruptor por vacante (`job_postings.direct_message_enabled`, apagado por omisión, D15) solo cuenta con la bandera encendida.

## Alternativas descartadas

| Alternativa | Por qué no |
|---|---|
| Dentro de `ats` | Una conversación no es una postulación y existe sin vacante; mezclaría visibilidades distintas |
| Correo electrónico como canal | Revelaría el correo del candidato (D9), no se podría moderar ni borrar y escaparía de la privacidad (D36) |
| *Websockets* o SSE | Conexiones abiertas en un monolito de un solo proceso y sin SPA (ADR-0005): el sondeo cada 15 s basta con la escala del piloto |
| Un servicio externo de chat | Datos personales fuera del control del proyecto y un ADR de proveedor sin presupuesto (ADR-0026) |
| Que un operador pueda leer cualquier conversación | Contradice D36; solo las reportadas |
| Cifrado de extremo a extremo | Impide la moderación de lo reportado y no está pedido; el contenido se protege por RLS y cifrado en reposo del proveedor |

## Consecuencias

- **Riesgos que el diseño acota, no elimina:** acoso (bloqueo silencioso, reporte, suspensión), spam (cuotas y un solo mensaje antes de abrir), *phishing* por enlaces (sin vistas previas, `nofollow`, reporte) y suplantación de reclutadores (solo verificados, ADR-0029). Quedan en el modelo de amenazas como T-M1 a T-M6.
- Exigir que la exclusión y los procesos activos se evalúen en cada contacto añade una consulta por intento; es aceptable a la escala del piloto.
- El cifrado en reposo a nivel de aplicación queda fuera: se evalúa si el responsable lo pide tras la revisión legal (TD-052).
- Hay que construir un canal de operador para conversaciones reportadas y ampliar ARCH-04 para el módulo nuevo.
- La implementación se hace en el orden del TDD: primero el descubrimiento con identidad (ADR-0035), porque la mensajería depende de sus reglas de quién puede contactar a quién.
