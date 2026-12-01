# TDD — Ciclo de vida de la cuenta: eliminación, anonimización y cascada a Clavaris
## Sistema Inteligente de Análisis de Compatibilidad CV-Vacante con CRM de Postulaciones

| Campo | Valor |
|---|---|
| **Estado** | 🟡 En revisión |
| **Versión** | 1.3. Descarga de los datos propios (§12). Antes, 1.2: El borrado en Clavaris se reintenta hasta que conste, con métrica y alerta, y la Secret Key de cada entorno se crea, verifica y rota con un script (§10) |
| **Fecha** | 29-nov-2026 |
| **Documentos relacionados** | ADR-0013 (decisión), ADR-0016 (bandeja de salida), ADR-0020 (cadenas de seguridad), BR-DATA-02 a 06, `domain-model.md` §4.2, `security-architecture.md` §10, `tdd/auth-module.md`, `tdd/cv-module.md` §9, `architecture-review-2026-11/06-spike-contrato-clavaris.md` (G1, addenda 5 y 12), TD-020 |

---

## 1. Qué cubre este documento

ADR-0013 decidió **qué** pasa cuando alguien elimina su cuenta: un periodo de gracia, la anonimización (nunca el borrado físico) y la cascada a Clavaris. Este documento decide **dónde y cómo**, porque hasta ahora faltaba todo menos una pieza. `anonymizeprofiledata` (de `cv`) existía y nadie la llamaba (TD-020).

Ya existía:
- **En `auth`:** las columnas `deletion_status`, `deletion_requested_at`, `scheduled_anonymization_at` y `anonymized_at` de `accounts`, y el rechazo de una cuenta en eliminación o anonimizada en cada petición (`resolveactor`).
- **En `cv`:** `anonymizeprofiledata`, con su evento `profile.anonymized`, al que `matching` ya reacciona anulando el vector del perfil. También el borrado físico de la foto y los CV por la bandeja (ADR-0021 §6).
- **En las sugerencias:** las cuentas que `auth` no resuelve como activas ya no se puntúan ni se sugieren, porque `cv` solo trata como candidatas las cuentas resueltas. Una cuenta en gracia, por tanto, ya no es descubrible (BR-DATA-04).

## 2. Hallazgo previo: hoy no se puede cancelar volviendo a entrar

BR-DATA-04 dice que volver a iniciar sesión durante la gracia cancela la eliminación. Hoy `ActorFilter` responde `403 ACCOUNT_PENDING_DELETION` a toda petición de una cuenta pendiente, y el login no hace nada con la eliminación. Así que una cuenta que la pidiera ya no podría deshacerla. Este documento añade la cancelación al login (§4, D2).

## 3. Decisiones

| ID | Decisión | Por qué |
|---|---|---|
| **D1** | **`auth` es dueño del estado y de Clavaris; `cv` es dueño del lote.** El estado de la cuenta (`ACTIVE → PENDING_DELETION → ANONYMIZED`) y la llamada a Clavaris viven en `auth`. El lote que recorre las solicitudes vencidas vive en `cv` | La dependencia entre módulos va de `cv` a `auth`, nunca al revés: solo un módulo que dependa de los dos puede, en una transacción, anonimizar los datos de `cv` y marcar la cuenta. Resuelve la pregunta abierta de `domain-model.md` §8 |
| **D2** | **Solo un login interactivo cancela.** Lo cancela el login OIDC de la web, antes de resolver la cuenta. Un Bearer de la API de una cuenta pendiente sigue recibiendo `403 ACCOUNT_PENDING_DELETION`. Vencido el plazo, entrar ya no cancela: la cuenta espera al lote | «Volver a iniciar sesión» es un acto deliberado. Un Bearer emitido antes de la solicitud no lo es |
| **D3** | **La cascada a Clavaris es asíncrona y se reintenta hasta que conste.** El lote marca la cuenta y publica `account.anonymized` en la misma transacción; el consumidor hace el primer intento. Quien insiste después es `retrypendingidentityerasures`, cada hora, a partir del estado guardado | Una llamada HTTP no puede ir dentro de la transacción. La bandeja sola no basta: abandona tras 10 intentos (unos 7 a 14 minutos), y una clave sin configurar o un Clavaris caído más tiempo dejaban la identidad sin borrar para siempre (corregido el 30-nov-2026) |
| **D4** | **La cascada es idempotente sin oráculo.** Se considera hecha cuando ya se registró un 2xx (`identity_erased_at`) o cuando el webhook `account.deleted` ya marcó la identidad como borrada. Un 403 **no** es un éxito | Clavaris responde 403 igual a un id ajeno, inexistente o ya borrado (ADR-0047 de Clavaris). Si un 2xx se perdió, el webhook cierra el ciclo; si nunca llega, la cuenta sigue pendiente y la alerta `IdentityErasureOverdue` avisa pasado un día |
| **D5** | **Se elimina la cuenta entera.** No se ofrece eliminar una sola capacidad | Las dos capacidades comparten el `ProfessionalProfile` (ADR-0008); quitar una capacidad es otra función, no una eliminación (pregunta abierta de ADR-0013) |
| **D6** | **La portabilidad (copia de los datos antes de borrar) queda fuera del MVP** | Pregunta abierta de ADR-0013 sin regla que la pida |
| **D7** | **El plazo es configurable**: `jobseeker.auth.account-deletion.grace-period-days`, por defecto 30, de 1 a 365 | BR-DATA-04: no se fija en el código |

## 4. Casos de uso

| Módulo | Carpeta | Qué hace |
|---|---|---|
| `auth` | `requestaccountdeletion` | `ACTIVE → PENDING_DELETION`, con la fecha de la solicitud y la de anonimización (solicitud + plazo), como *compare-and-set* sobre el estado |
| `auth` | `cancelaccountdeletion` | `PENDING_DELETION → ACTIVE`, solo si el plazo no venció; borra las dos fechas. Lo llama el login web |
| `auth` | `listexpiredaccountdeletions` | Interna: las cuentas pendientes cuyo plazo venció, en lotes acotados |
| `auth` | `completeaccountdeletion` | Interna: `PENDING_DELETION → ANONYMIZED` si el plazo venció, y en la misma transacción el evento `account.anonymized` (solo el identificador, BR-DATA-01) |
| `auth` | `eraseclavarisidentity` | Interna, la dispara el evento: borra la identidad en Clavaris (BR-DATA-06) y registra el 2xx en `identity_erased_at` (D3, D4) |
| `auth` | `retrypendingidentityerasures` | Interna, cada hora: vuelve a pedir el borrado de las cuentas anonimizadas que aún no constan como borradas |
| `cv` | `anonymizeexpiredaccountdeletions` | El lote: por cada cuenta vencida, y en una transacción por cuenta, marca la cuenta en `auth` y anonimiza sus datos de `cv` con `anonymizeprofiledata`. Si alguien canceló justo antes, la marca falla y no se anonimiza nada |

**Orden dentro de la transacción de cada cuenta:** primero se marca la cuenta en `auth` (el *compare-and-set*), después se anonimizan los datos de `cv`. Si la anonimización falla, la marca se deshace y el próximo pase lo reintenta.

## 5. API y pantallas

- **API:** `POST /api/v1/me/deletion-request` responde `202` con el estado y la fecha de anonimización. Una cuenta ya pendiente no llega (`403 ACCOUNT_PENDING_DELETION` de la cadena); una carrera perdida responde `409 STALE_STATE`.
- **Pantallas:**
  - `GET /app/account/deletion` explica qué se conserva, qué se anonimiza y el plazo.
  - `POST /app/account/deletion` registra la solicitud y muestra cómo cancelarla, con el botón de cerrar sesión. La sesión ya no sirve para otra cosa, porque la cuenta queda suspendida.
  - El inicio enlaza la pantalla, y muestra un aviso cuando un login acaba de cancelar una eliminación.

## 6. Datos y configuración

- **Migración de `auth`:** añade `identity_erased_at` (cuándo Clavaris confirmó el borrado).
- **Clavaris:** una Secret Key de la organización de JobSeeker con solo `platform:accounts:delete` (ADR-0013).
  - Pide un token nuevo en cada llamada, con `client_credentials` en `{base}/oauth2/token` (ADR-0023 de Clavaris), y llama a `POST {base}/api/v1/admin/accounts/{id}:delete`.
  - Variables: `CLAVARIS_ADMIN_BASE_URL`, `CLAVARIS_SECRET_KEY_ACCOUNT_DELETE_ID` y `CLAVARIS_SECRET_KEY_ACCOUNT_DELETE_SECRET`.
  - Sin esas variables, la cascada falla y reintenta; la anonimización local no depende de ella.
- **El lote:** `jobseeker.cv.account-anonymization-interval` (1 h por defecto) y `…-batch-size` (100).

## 7. Pruebas

- **Unitarias:** cada caso de uso con almacenes en memoria, incluidas la cancelación con el plazo vencido, la carrera entre cancelar y anonimizar, y la cascada repetida.
- **Adaptadores JDBC:** contra PostgreSQL 17, con el *compare-and-set* de cada transición.
- **Cliente de Clavaris:** contra un servidor HTTP falso que comprueba el token, la ruta y cada respuesta (2xx, 403 y 5xx).
- **Punta a punta en `app`:**
  - pedir la eliminación por la web y por la API;
  - quedar suspendido;
  - cancelar con un login;
  - vencer el plazo, ejecutar el lote y comprobar los datos de `cv` anonimizados, la postulación conservada y la llamada a Clavaris.

## 8. Las vacantes de un reclutador que elimina su cuenta (BR-JOB-23 a 25, TD-051)

Decidido por el responsable el 29-nov-2026, y **ampliado el mismo día** con un reclutador de respaldo: si la cuenta tiene uno aceptado en su empresa, las vacantes de la empresa pasan a él al pedir la eliminación y vuelven si se cancela; sin respaldo, las publicadas se cierran al anonimizar. El diseño completo está en `tdd/company-backup.md` y ADR-0024.

## 9. Aceptación de la política de privacidad y los términos (TD-052)

El mecanismo está construido. **Los textos no:** siguen siendo borradores sin revisión legal (🔴) y no se publican.

- **Configuración:** cada documento (`TERMS`, `PRIVACY`) tiene una versión y la URL donde se publicó **ya revisado** (`LEGAL_*_VERSION`, `LEGAL_*_URL`).
  - Sin versión no se exige: así se despliega hoy.
  - Con versión y sin URL, la aplicación no arranca: nadie debe aceptar lo que no puede leer.
- **Registro:** `legal_acceptances` guarda qué versión aceptó cada cuenta y cuándo. Solo se insertan filas, sin datos personales, y se conservan tras anonimizar, porque son la evidencia de la base del tratamiento.
- **Cuándo se pide:** el filtro que sigue a la resolución de la cuenta lleva a `/app/legal/acceptance` (en HTMX, con `HX-Redirect`) mientras falte aceptar alguna versión vigente; la API responde `403 LEGAL_ACCEPTANCE_REQUIRED`. Una versión nueva vuelve a pedirla.
- **Quien no acepta puede irse:** la pantalla, cerrar sesión y pedir la eliminación quedan siempre abiertas (BR-DATA-02).
- **Nadie acepta lo que no vio:** si se publica otra versión entre ver la pantalla y enviarla, se vuelve a mostrar.
- **Lo que falta, fuera del código:** la revisión legal de `docs/06-operational/`, publicar los textos revisados y configurar sus versiones y URL en cada entorno.

## 10. La cascada en cada entorno, y su validación contra Clavaris real

### 10.1 Qué necesita cada entorno

| Variable | Qué es |
|---|---|
| `CLAVARIS_ADMIN_BASE_URL` | Raíz de Clavaris, sin `/o/{id}` |
| `CLAVARIS_SECRET_KEY_ACCOUNT_DELETE_ID` y `…_SECRET` | Secret Key de la organización de JobSeeker con **solo** `platform:accounts:delete` |
| `CLAVARIS_WEBHOOK_SECRET` | Para `account.deleted`, la otra confirmación del borrado |

Cada entorno tiene **su propia** clave. Van en el gestor de secretos del entorno, nunca en el repositorio; `docker-compose.yml` las pasa al contenedor. Con el perfil `prod` la aplicación **no arranca** sin las tres primeras (`jobseeker.auth.clavaris.admin.required`).

### 10.2 Crear, verificar, rotar y revocar

**Antes de empezar** hacen falta las cuatro cosas; si falta una, no se crea la clave:

1. El Clavaris de ese entorno, encendido y alcanzable por `https` (`CLAVARIS_ADMIN_BASE_URL`).
2. La organización de JobSeeker registrada en él (`CLAVARIS_ORGANIZATION_ID`).
3. Su credencial de plataforma, de quien opera ese Clavaris (`CLAVARIS_PLATFORM_CLIENT_ID` y `…_SECRET`).
4. Un JobSeeker desplegado en ese entorno, con un gestor de secretos donde guardar la clave: una clave sin dónde guardarse es un secreto de borrado suelto.

`scripts/clavaris-secret-key.sh` (su cabecera lista las variables). La credencial de plataforma de Clavaris, que alcanza todas las organizaciones, la usa solo el operador de Clavaris para esa ejecución; JobSeeker no la guarda.

1. **Crear:** `scripts/clavaris-secret-key.sh create ./clave.env`. Se niega si ya hay una clave de borrado activa y no imprime el secreto.
2. **Cargar** las tres variables de `clave.env` en el gestor de secretos y borrar el archivo.
3. **Verificar** con las variables del entorno: `… verify`. No borra nada: comprueba que la clave da token, que es de la organización indicada con ese único alcance, que no obtiene otros y que pedir borrar un identificador inexistente responde `403`.
4. **Reiniciar** la aplicación.
5. **Rotar** (periódicamente y ante una sospecha): `… rotate <client_id> ./clave.env`. El secreto anterior **deja de valer en el acto**, así que se carga el nuevo y se reinicia enseguida; lo que falle entre medias lo recoge el reintento.
6. **Revocar:** `… revoke <client_id>`.

Antes de confiar en una clave nueva en un entorno que no sea producción, `ClavarisIdentityEraserLiveTest` (variables `CLAVARIS_LIVE_*`) prueba un borrado real sobre una cuenta **desechable**.

### 10.3 Vigilancia

- `jobseeker_auth_identity_erasures_pending` y `jobseeker_auth_identity_erasure_oldest_age_seconds`.
- Alerta **`IdentityErasureOverdue`** (crítica): un borrado pendiente desde hace más de un día.
- `jobseeker_usecase_total{use_case="erase_clavaris_identity"}`: `unavailable` sostenido es una credencial que falta o se revocó; `refused` sostenido, una cuenta que Clavaris no reconoce como de esta organización.

### 10.4 Validación contra Clavaris real

**Script (30-nov-2026)**, contra una instancia aislada y desmontada del mismo JAR: `create` genera la clave sin imprimir el secreto, en un archivo `600`; una segunda `create` se niega; `verify` pasa, y falla con otra organización, con un secreto mal copiado y con `http` fuera de localhost; la cascada de la aplicación (`ClavarisIdentityEraserLiveTest`) borró con esa clave; `rotate` invalidó el secreto anterior en el acto; tras `revoke` la clave no da token.

**Todavía en ningún entorno real:** no hay *staging* ni producción desplegados (ADR-0026). Los pasos de §10.2 se ejecutan al crear cada uno (TD-057).

**Primera validación (29-nov-2026)**, contra una instancia aislada del JAR de Clavaris del 20-nov-2026, con Postgres y Redis propios y secretos de prueba (la instancia se desmontó y los secretos se borraron al terminar):
- dos organizaciones creadas por la API real y una Secret Key de la primera con solo `platform:accounts:delete`;
- una cuenta de cada organización, insertada en la base desechable con su credencial, porque la API no crea cuentas: nacen del registro alojado.

| Caso | Resultado |
|---|---|
| Borrar la cuenta de la otra organización | `403`; la cuenta sigue en la base de Clavaris |
| Borrar la cuenta propia | `2xx`; la cuenta desaparece de la base |
| Repetir el borrado de la propia | `403` (no `404`): confirma que no se puede tomar un 403 por éxito (D4) |
| Un identificador inexistente | `403` |

## 11. Fuera de este documento

- **El perfil de reclutador**, que no existe todavía (Ola 3): su anonimización llega con él.

## 12. Descargar los datos propios (REQ-C-05, NFR-PRIV-02, 1-dic-2026)

- **`exportmydata` (`auth`):** junta lo que cada módulo guarda de la persona y lo entrega al momento. Cada módulo implementa `PersonalDataPort` con **sus propias tablas**; `app` aporta las acciones auditadas. La exportación queda auditada.
- **Formato:** un ZIP con `datos.json` (una sección por clase de dato) y `archivos/` con los CV y la foto. Si el almacén no responde, el archivo se anota en `filesNotAvailable` y el resto se entrega. No se guarda copia en el servidor. El PDF que menciona REQ-C-05 se cubre con los propios archivos; no se genera un resumen en PDF.
- **Solo lo propio:** ningún dato de otra persona (ni su identificador, salvo la lista de exclusión que la propia persona armó), **sin el motivo interno de rechazo** (BR-TRACK-03), y solo los puntajes que la persona vio o de las vacantes a las que postuló (BR-VIS-01). De las sugerencias, cuántas veces apareció por mes, sin decir a quién.
- **Fuera a propósito:** vectores, colas, claves de idempotencia, bandeja de salida y correspondencias internas. Una prueba exige que **cada tabla de la base** esté exportada o excluida con su motivo.
- **Superficies:** `/app/account/export` (la descarga es un `POST` con CSRF) y `GET /api/v1/me/export`, con límite de tasa propio (`export`, 5 por hora).
- **Límite:** una cuenta con la eliminación pedida ya no puede entrar; la pantalla de eliminación avisa de descargar antes.
