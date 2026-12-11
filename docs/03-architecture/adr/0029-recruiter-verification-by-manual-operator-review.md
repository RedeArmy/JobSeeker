# ADR-0029: Verificación de reclutadores por revisión manual de operadores
## Sistema Inteligente de Análisis de Compatibilidad CV-Vacante con CRM de Postulaciones

| Campo | Valor |
|---|---|
| **Estado** | ✅ Aprobado — 25-nov-2026, por el responsable del proyecto |
| **Versión** | 1.1 — la **enmienda 1** quedó aprobada con condiciones el 11-dic-2026 (correo corporativo exige dominio de envío verificado y los dominios de la empresa, ADR-0024 enmienda 1) |
| **Fecha** | Noviembre 2026 |
| **Documento relacionado** | BR-ACCT-10, BR-ACCT-11, BR-JOB-22, REQ-R-10, REQ-R-11, amenaza T-N1, ADR-0022 (por escribir) |

---

## Contexto

Ver candidatos y publicar más vacantes depende de la confianza en la cuenta reclutadora (REQ-R-10): sin ella, cualquiera podría registrarse y recorrer la base de candidatos (amenaza T-N1). Hace falta decidir **quién** concede esa confianza. La verificación por correo corporativo exige un proveedor de correo que aún no existe (ADR-0022).

## Decisión

La verificación es **manual: la decide un operador de la plataforma**, como quedó construido en el PR #41.

1. Una cuenta pasa a `VERIFIED`, `SUSPENDED` o vuelve a `UNVERIFIED` solo por decisión de un operador (BR-ACCT-11), nunca por sí misma.
2. Ser operador es una lista de configuración (`jobseeker.auth.operators.account-ids`, vacía por defecto), no una capacidad que una cuenta pueda concederse. El canal responde `404` a quien no es operador y un operador no decide sobre sí mismo.
3. Cada cambio queda en `audit_log` en la misma transacción, sin datos personales.
4. **Sin `VERIFIED` no hay sugeridos** (REQ-R-10): `suggestcandidatesforjob` niega con `403 RECRUITER_NOT_VERIFIED` o `RECRUITER_SUSPENDED` antes de tocar la vacante, y cuenta los perfiles únicos mostrados contra una cuota por ventana de 24 h (REQ-R-11, TD-R27).

## Alternativas descartadas

| Alternativa | Por qué no ahora |
|---|---|
| Correo corporativo verificado | Necesita proveedor de correo (ADR-0022) y reglas contra dominios gratuitos; queda como vía **automática posterior** que no sustituye la decisión del operador sobre suspender |
| Organizaciones de Clavaris | Mezcla un concepto del proveedor de identidad con una bandera de negocio de JobSeeker (BR-ACCT-01 a BR-ACCT-05) |
| Un rol en la base de datos | Obliga a conceder privilegios por SQL, sin auditoría ni canal |

## Consecuencias

- Con pocos reclutadores la revisión manual alcanza y es el control más fuerte; a escala será un cuello de botella y habrá que añadir la vía automática con su propio ADR.
- Una cuenta nueva solo puede publicar hasta el tope de `UNVERIFIED` (BR-JOB-22) y no ve sugeridos hasta que un operador la verifique.
- Un operador comprometido es un riesgo que acota la auditoría y la lista de configuración; no hay un autoservicio que explotar.

---

## Enmienda 1 (aprobada, 11-dic-2026): correo corporativo, aval entre colegas e independientes

*Origen:* decisiones D21 a D23 y D43 del responsable (`tdd/direct-messaging-and-talent-discovery.md`). La decisión 1.0 dejó la vía automática como «adición posterior»; esta enmienda la define. **No sustituye** el control del operador sobre suspender.

### Qué cambia

1. **Un operador aprueba la empresa** (ADR-0024, ya construido). La verificación del **reclutador** deja de ser solo manual y gana dos vías:
   - **Correo corporativo:** se envía un correo de verificación a una dirección **del dominio de la empresa aprobada** (ADR-0022); los dominios genéricos (gmail, hotmail, outlook, yahoo y los de una lista que mantiene el operador) no valen. Al confirmarlo, la cuenta queda `VERIFIED` para esa empresa.
   - **Aval de un colega** ya verificado **por correo o por un operador** (D22).
2. **El primer reclutador de una empresa nueva** se verifica por correo o lo revisa un operador; no hay a quién avalarlo.
3. **Avales:** un colega verificado avala hasta **N** personas (`jobseeker.auth.verification.max-endorsements`, 5 por omisión); queda registrado quién avala a quién (`recruiter_endorsements`); si el avalista **pierde la verificación**, sus avalados pasan a **revisión** (no se suspenden solos); un avalado **no avala** a otros hasta tener su propia verificación por correo o por operador.
4. **Independiente verificado** (D23): insignia distinta, concedida **solo por un operador** tras revisar identidad y actividad (documento y perfil público). Contacta como los demás pero con **cuota menor**, **sin escribir a «No disponible»** y sin avalar. Cuenta como su propia empresa (D61). Las *startups* con dominio propio usan la vía de empresa.
5. **Insignias** (D43): *Empresa verificada*, *Independiente verificado* y *sin verificar*. Solo las dos primeras ven sugeridos y escriben. Se muestran en el perfil del reclutador y en su mensaje.
6. **Configurar el respaldo** (ADR-0024) exige estar verificado.

### Modelo

`recruiter_verifications` (cuenta, vía: `CORPORATE_EMAIL`, `ENDORSEMENT`, `OPERATOR`, `INDEPENDENT_OPERATOR`; empresa; estado; quién y cuándo), `recruiter_email_challenges` (la dirección, **que hay que guardar hasta enviar el correo y comprobar el dominio**; token de un solo uso con vigencia de 24 horas e intentos limitados; **se borra la fila al verificar o vencer**, y desde entonces solo queda la huella de la dirección). El evento del *outbox* lleva **solo el identificador del desafío**, nunca la dirección (ADR-0016) y `recruiter_endorsements`. El estado `VERIFIED/SUSPENDED/UNVERIFIED` de la 1.0 se conserva como el resultado visible; la tabla nueva explica **por qué**. Cada cambio se audita en la misma transacción (REQ-P-04).

### Amenazas y límites

- **Un correo corporativo no prueba que la persona sea reclutadora**, solo que trabaja en esa empresa: por eso la **empresa** la aprueba un operador. Un dominio comprometido o un buzón compartido son un riesgo que acota la cuota diaria.
- **Aval en cadena:** el límite N, que un avalado no avale y la revisión en cascada impiden que un solo reclutador comprometido legitime a muchos.
- El correo de verificación **no entra al log** (BR-DATA-01) y se envía por el *outbox* (ADR-0022). El dominio de la dirección debe coincidir con uno de los **`company_email_domains`** de la empresa aprobada (ADR-0024, enmienda 1); sin ese dato la vía de correo no existe para esa empresa.
- **Requisito operativo:** un dominio de envío verificado en cada entorno real (ADR-0022, ADR-0026); sin él esta vía no se enciende.

### Consecuencias

El cuello de botella del operador baja a aprobar empresas e independientes. La bandera `recruiter-email-verification` (`OFF`, ADR-0033) activa las vías nuevas; apagada, todo sigue como en la 1.0.

