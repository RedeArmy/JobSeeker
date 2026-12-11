# TDD — Verificación del reclutador e insignias
## Sistema Inteligente de Análisis de Compatibilidad CV-Vacante con CRM de Postulaciones

| Campo | Valor |
|---|---|
| **Estado** | 🟡 En construcción — primer bloque de la Ola 3 tras los ADR aprobados (11-dic-2026) |
| **Versión** | 1.0 |
| **Fecha** | 11 de diciembre de 2026 |
| **Documentos relacionados** | ADR-0029 (enmienda 1), ADR-0024 (enmienda 1), ADR-0022, ADR-0033, `tdd/direct-messaging-and-talent-discovery.md` D21 a D23 y D43, `tdd/company-backup.md`, BR-ACCT-09 a 17, BR-VER-01 a 12, amenaza T-N1 |

---

## 1. Qué se construye

Hoy un operador es el único que pasa a un reclutador a `VERIFIED`. Este bloque añade **tres vías** más y las **insignias** que se ven en su perfil:

| Vía | Quién la concede | Insignia |
|---|---|---|
| Operador (la de hoy) | Un operador | **Empresa verificada** |
| **Correo corporativo** | El propio reclutador, al confirmar un correo del dominio de su empresa aprobada | **Empresa verificada** |
| **Aval de un colega** | Un colega de la misma empresa ya verificado por correo o por operador | **Empresa verificada** |
| **Independiente verificado** | Solo un operador, tras revisar identidad y actividad | **Independiente verificado** |

Sin ninguna: **sin verificar** (no ve sugeridos ni escribe, ADR-0029). `SUSPENDED` conserva su efecto y no tiene insignia.

## 2. Modelo

El estado `accounts.recruiter_verification` (`UNVERIFIED`/`VERIFIED`/`SUSPENDED`) **no cambia** y sigue siendo lo que `job` y `matching` leen. Una tabla nueva explica **por qué**:

| Tabla | Contenido |
|---|---|
| `recruiter_verifications` | Una fila por cuenta verificada: `kind` (`COMPANY` o `INDEPENDENT`), `method` (`OPERATOR`, `CORPORATE_EMAIL`, `ENDORSEMENT`, `INDEPENDENT_OPERATOR`), `company_id` (para `COMPANY` por correo o aval), `decided_by` (operador) o `endorsed_by` (colega), `needs_review`, `verified_at`. Se borra al dejar de ser `VERIFIED`. Una cuenta `VERIFIED` sin fila (anterior a este bloque) se lee como `COMPANY` por `OPERATOR` |
| `company_email_domains` | `(company_id, domain)`; los pone un operador; ninguno puede ser genérico |
| `recruiter_email_challenges` | Un desafío por intento: cuenta, empresa, dirección (**solo hasta enviar el correo**; después y al terminar no queda dato personal), vencimiento a 24 h, estado |
| `recruiter_endorsements` | `(endorser, endorsed)`, activo o revocado, con la fecha |

La **insignia** se deriva: `VERIFIED` + `kind` → *Empresa verificada* o *Independiente verificado*; cualquier otro estado → sin insignia. Se expone por `GetRecruiterBadgeUseCase` (una cuenta o varias), que es lo que lee `job` para el perfil público.

## 3. Reglas

1. **Correo corporativo.** Solo una cuenta con la capacidad de reclutador y una **pertenencia activa** a una empresa aprobada (ADR-0024) que tenga al menos un dominio. La dirección debe pertenecer a uno de esos dominios y **no** a la lista de dominios genéricos (`jobseeker.auth.verification.generic-domains`). Una cuenta solo puede tener **un desafío vigente**; pedir otro invalida el anterior. Como máximo 5 desafíos al día por cuenta.
2. **Confirmación.** El enlace lleva `desafío.firma` (HMAC-SHA256, clave distinta de la de las bajas): no hay token que guardar. Se confirma **con la sesión de la misma cuenta**, una sola vez y antes del vencimiento; toda ficha inválida responde igual. La firma de 256 bits hace innecesario contar intentos. Al confirmar: `VERIFIED`, `COMPANY`, `CORPORATE_EMAIL`, y la fila del desafío se borra, **la dirección con ella**.
3. **Aval.** Puede avalar quien está `VERIFIED` por `CORPORATE_EMAIL` u `OPERATOR` (no por `ENDORSEMENT`) y tiene una pertenencia activa en la misma empresa que el avalado, que está `UNVERIFIED`. Máximo `max-endorsements` (5) avales activos por persona. Nadie se avala a sí mismo.
4. **Cascada.** Si quien avaló deja de estar `VERIFIED`, sus avales se **revocan** y los avalados quedan en `needs_review` (siguen verificados hasta que un operador decida; no se suspenden solos, D78). Aparecen marcados en la lista del operador.
5. **Independiente.** Solo un operador, y solo si la cuenta **no** tiene una pertenencia activa a una empresa (para una empresa usa la vía de empresa). Cuenta como su propia empresa. No avala.
6. **Operador.** Nadie se verifica a sí mismo; cada concesión o retiro queda en `audit_log` con la vía, sin datos personales (REQ-P-04).
7. **Quien deja la empresa** (BR-ACCT-12) pierde una verificación `COMPANY` que dependía de ella (`CORPORATE_EMAIL` o `ENDORSEMENT`): vuelve a `UNVERIFIED`. La de `OPERATOR` se conserva.
8. Todo lo nuevo (correo, aval, independiente y dominios) está detrás de la bandera `recruiter-email-verification` (`OFF`, ADR-0033); apagada, solo existe la vía del operador y todo sigue como hoy.

## 4. Superficies

- **API del reclutador:** `GET /api/v1/me/recruiter-verification` (estado, insignia y vías disponibles), `POST .../email` (pide el correo), `POST .../email/confirm` (la ficha), y `POST .../endorsements`, `DELETE .../endorsements/{accountId}`; los colegas que se pueden avalar viajan en el propio estado.
- **API del operador:** `PUT/DELETE /api/v1/admin/companies/{companyId}/email-domains/{domain}`, `PUT /api/v1/admin/recruiters/{accountId}/verification/independent`. `GET /api/v1/admin/recruiters` ya existente añade `badge`, `method` y `needsReview`.
- **Pantallas:** «Mi verificación» (`/app/recruiter-verification`, enlazada desde `/app/account/recruiter`) muestra el estado y la insignia, pide el correo y permite avalar a colegas; la lista del operador (`/app/operator/recruiters`) muestra la insignia, la vía y la revisión pendiente, y permite verificar como independiente; los dominios de la empresa se gestionan solo por la API del operador (no hay pantalla en este bloque).
- **Perfil público** del reclutador (BR-ACCT-08): muestra la insignia que corresponda, en lugar del indicador simple de hoy.

## 5. Fuera de este bloque

Los alias de empresa y la detección del empleador (ADR-0035) y las cuotas diferenciadas para independientes (mensajería) llegan con sus pasos; aquí solo queda la insignia que los hará posibles. El correo exige un **dominio de envío verificado** en cada entorno real.
