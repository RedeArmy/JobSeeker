# TDD — Notificaciones por correo y copia del correo de la cuenta
## Sistema Inteligente de Análisis de Compatibilidad CV-Vacante con CRM de Postulaciones

| Campo | Valor |
|---|---|
| **Estado** | 🟡 En revisión — ADR-0022 aprobado el 1-dic-2026; sub-pasos 1 a 3 construidos |
| **Versión** | 1.0 |
| **Fecha** | 1-dic-2026 |
| **Documentos relacionados** | ADR-0022, ADR-0016, ADR-0020, ADR-0027, ADR-0032, TD-054, BR-ACCT-16, BR-DATA-01, BR-DATA-05, REQ-C-05, `tdd/account-lifecycle.md` |

---

## 1. Qué cubre

Cuatro sub-pasos del ADR-0022. Los tres primeros están en este TDD y se construyen juntos; el cuarto queda definido y se construye con `ats` y `tracker`.

| Sub-paso | Qué entrega | Estado |
|---|---|---|
| 1 | `account_contacts`: la copia del correo, escrita al iniciar sesión y por `account.email_changed` | ✅ Construido |
| 2 | Puerto de correo, adaptador SMTP, trabajador de envío y registro de entregas | ✅ Construido |
| 3 | Cada aviso de `auth` sale por correo, con preferencias y baja de un clic (cierra TD-054) | ✅ Construido |
| 4 | Estados de postulación (BR-TRACK-02) | ✅ Construido (§12), detrás de la bandera `application-update-notices` |
| 4b | Solicitudes de información (BR-FUP-04) e invitación directa de elegibilidad (BR-ELIG-09) | ✅ Construidas: invitación directa (aviso `ELIGIBILITY_INVITATION`, `tdd/job-module.md` §10.7) y solicitudes de información (`FOLLOW_UP_REQUEST` al candidato, `FOLLOW_UP_ANSWERED` al reclutador, `tdd/ats-tracker-modules.md` §10.5) |

## 2. Reparto de responsabilidades

| Pieza | Dónde | Por qué ahí |
|---|---|---|
| `EmailSenderPort`, `EmailMessage` | `common.application.mail` | Un puerto técnico compartido, como el almacén (ADR-0021); ningún módulo conoce SMTP |
| `SmtpEmailSender`, configuración `MAIL_*` | `app.infrastructure.mail` | Un adaptador por tecnología vive en `app` |
| `account_contacts`, preferencias, entregas, avisos | `auth` | Son datos de la cuenta; `auth` ya es dueño de `account_notices` |
| Consumidor del aviso nuevo | `auth.infrastructure.adapter.in.event` | Cada módulo aporta sus consumidores a la bandeja (ADR-0016, decisión 12) |
| Pantalla y API de preferencias, página de baja | `app` (`/app/account/notifications`, `/api/v1/me/notification-preferences`, `/notificaciones/baja`) | Es web de cuenta, como `/app/account/recruiter` |

## 3. Sub-paso 1 — La copia del correo

**Tabla `account_contacts`** (migración `auth`, ADR-0027): `account_id` (clave primaria y foránea a `accounts`), `email`, `email_verified`, `source_occurred_at`, `updated_at`. Una restricción rechaza un correo vacío, de más de 320 caracteres o con espacios y saltos de línea (un salto de línea en un destinatario es una inyección de cabeceras).

**Dos fuentes, una regla: gana la más reciente** (`source_occurred_at`). Un valor solo reemplaza a otro si su instante es **posterior**; un evento desordenado o repetido no hace nada.

| Fuente | Instante | `email_verified` |
|---|---|---|
| Inicio de sesión (`AccountProvisioningSuccessHandler`) | `iat` del `id_token` | La reclamación `email_verified` (ausente = falso) |
| Webhook `account.email_changed` | `occurredAt` del evento | Verdadero: Clavaris solo lo emite tras confirmar la dirección nueva |

- **El login no recrea lo borrado:** una cuenta anonimizada no guarda correo (BR-DATA-05); el registro se omite si `deletionStatus` es `ANONYMIZED`.
- **El webhook ya no reduce todo a identificadores.** `ClavarisWebhookParser` conserva el campo `email` solo de `account.email_changed` y lo entrega al caso de uso, que lo aplica **en la misma transacción** y no lo publica en la bandeja ni lo escribe en un registro. `HandleClavarisWebhookCommand` redefine `toString` para no mostrarlo. El resto de los tipos sigue sin leer ningún dato personal.
- Una cuenta sin fila (anterior a esta función) la gana en su siguiente inicio de sesión o cambio de correo; mientras tanto sus avisos terminan `SKIPPED` (§5).
- **Anonimizar** borra la fila y las preferencias en la misma sentencia que marca la cuenta (`JdbcAccountDeletionRepository.markAnonymized`); la entrega conserva el aviso y su estado, sin dirección.
- **Exportar** incluye `contact`, `notificationPreferences` y `notificationDeliveries` (REQ-C-05).

Casos de uso: `recordaccountcontact` (login) y la rama `EMAIL_CHANGED` de `handleclavariswebhook`, que comparten `AccountContactStorePort`.

## 4. Sub-paso 2 — Envío

**Puerto** (`common`): `EmailSenderPort.send(EmailMessage)` y `isAvailable()`. `EmailMessage`: destinatario, asunto, cuerpo de texto y cabeceras extra. Lanza `EmailDeliveryException` si el proveedor no acepta el mensaje.

**Adaptador** (`app`): `SmtpEmailSender` sobre `JavaMailSender` (`spring-boot-starter-mail`, versión de la BOM de Spring Boot). Propiedades `jobseeker.mail.*` desde `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM` (en Resend: usuario `resend`, clave de API como contraseña, puerto 587). **Con usuario se autentica y exige STARTTLS; sin usuario la conexión es plana**, que es lo que habla Mailpit. Sin `MAIL_HOST` y `MAIL_FROM` no está disponible: la aplicación arranca, se registra una advertencia y los envíos terminan `SKIPPED/NOT_CONFIGURED`; con `jobseeker.mail.required` (perfil `prod`) no arranca. Tiempos de conexión, lectura y escritura configurables (5, 10 y 10 s). El indicador de salud de correo de Spring está apagado: un proveedor caído no debe sacar a la aplicación de servicio.

**Tabla `notification_deliveries`**: `notice_id` y `channel` (clave primaria compuesta; hoy solo `EMAIL`), `status` (`PENDING`, `SENT`, `SKIPPED`), `reason`, `attempts`, `created_at`, `updated_at`. No guarda dirección ni cuerpo.

**Flujo.** `JdbcCompanyRepository.add` (el adaptador de `NoticeStorePort`) inserta el aviso y publica `account.notice_created` en la bandeja **en la misma transacción**, con el aviso como agregado y carga `{"noticeId","accountId"}`, sin datos personales ni el tipo del aviso. `SendNoticeEmailConsumer` (nombre `send-notice-email`) llama al caso de uso `sendnoticeemail`, que:

1. Crea la fila de entrega si no existe; si ya está `SENT` o `SKIPPED`, termina (idempotente, ADR-0016).
2. Si el correo no está disponible → `SKIPPED/NOT_CONFIGURED`. Sin fila de contacto → `SKIPPED/NO_CONTACT`. Dirección no verificada con `require-verified` → `SKIPPED/UNVERIFIED`. Categoría apagada y aviso no obligatorio → `SKIPPED/OPTED_OUT`.
3. Arma el mensaje (§6) y lo envía. Éxito → `SENT`. Un fallo del proveedor suma un intento y **lanza**, para que la bandeja reintente con retroceso; agotados los intentos, el evento pasa a muertos y se ve en las métricas de la bandeja.

La bandeja llama al consumidor **sin transacción** (puede tardar); el caso de uso abre las suyas, cortas, para leer y para registrar el resultado, y envía fuera de ellas.

**Tope de envíos.** `jobseeker.mail.max-per-minute` (por defecto 30, 0 = sin tope): ventana deslizante de un minuto en el adaptador; al superarla lanza y el evento espera su reintento. Protege el plan del proveedor. Es por instancia, que hoy es una.

## 5. Sub-paso 3 — Avisos, preferencias y baja

**Categorías** (`NotificationCategory`): `ACCOUNT`, `INVITATIONS` y `APPLICATIONS` (la usa el sub-paso 4). Por defecto todas activas.

| Aviso (`NoticeType`) | Categoría | Se puede apagar |
|---|---|---|
| `MEMBERSHIP_APPROVED`, `MEMBERSHIP_REJECTED`, `REMOVED_FROM_COMPANY`, `POSTINGS_CLOSED` | `ACCOUNT` | **No**: cambian lo que la persona puede hacer |
| `BACKUP_*`, `POSTINGS_RECEIVED`, `POSTINGS_RETURNED` | `ACCOUNT` | Sí |
| `RECONTACT_INVITATION`, `INVITATION_ACCEPTED` | `INVITATIONS` | Sí |

Lo que una preferencia deja de enviar sigue visible dentro de la aplicación.

**Tabla `notification_preferences`**: `account_id`, `category`, `enabled`; solo guarda lo que la persona cambió.

**Superficies.**
- `GET`/`PUT /api/v1/me/notification-preferences` y la pantalla `/app/account/notifications` (mínima; la interfaz se rehace después).
- **Baja de un clic:** cada correo opcional lleva `List-Unsubscribe` (https) con `List-Unsubscribe-Post: List-Unsubscribe=One-Click` (RFC 8058) y un enlace en el pie. `GET /notificaciones/baja?t=…` muestra una confirmación con un formulario; `POST` (del formulario o del cliente de correo) apaga la categoría. El `GET` no cambia nada, para que un antivirus que abre enlaces no dé de baja a nadie.
- El token es `cuenta.categoría.firma` con HMAC-SHA256 y la clave `NOTIFICATIONS_UNSUBSCRIBE_KEY` (obligatoria con el perfil `prod`, igual que `NOTIFICATIONS_BASE_URL`; sin ellas los avisos se omiten como `NOT_CONFIGURED`). No caduca: una baja debe funcionar siempre. Se compara en tiempo constante. Cualquier token inválido responde igual, sin decir por qué.
- Esas dos rutas son públicas y el `POST` queda **fuera de CSRF**: el token firmado es la autorización y un cliente de correo no tiene sesión. Tienen su propio límite por IP (política `unsubscribe`, 20 por minuto) y no cuentan como actividad del producto.

## 6. Contenido

Texto plano en español, sin HTML: asunto «JobSeeker: <resumen>» y un cuerpo con la frase del aviso, el enlace a `{base-url}/app/home` y, si es opcional, el pie de baja. Nunca lleva puntajes, salarios, texto del CV ni datos de otra persona. Las frases son las mismas del inicio (`HomeController`), repetidas en `NoticeTexts`; una prueba exige que cada `NoticeType` tenga la suya. El HTML con plantilla llegará con la nueva interfaz (TD-060).

## 7. Observabilidad

La métrica de negocio estándar `jobseeker_usecase_total{use_case="send_notice_email"}` con `outcome` ∈ `sent`, `failed`, `already_done`, `notice_gone` y `skipped_<motivo>` (`not_configured`, `no_contact`, `unverified`, `opted_out`); y `record_account_contact`, `set_notification_preference` y `unsubscribe_from_notifications` para lo demás. Registros con `traceId` y `accountId` y **nunca** la dirección. La antigüedad del evento más viejo sin enviar sale de las métricas de la bandeja.

## 8. Pruebas

| Qué | Cómo |
|---|---|
| `account_contacts`: gana el más reciente, mismas condiciones repetidas, anonimizar borra | Contra PostgreSQL 17 real (ADR-0032) |
| Login registra el correo; omite si no hay reclamación o la cuenta está anonimizada | Prueba del manejador |
| `account.email_changed` aplica la dirección, no la deja en la bandeja ni en el registro | Parser, caso de uso y prueba de integración del webhook firmado |
| Decisión de envío (`SENT`, cada `SKIPPED`, reintento ante fallo, idempotencia) | Caso de uso con puertos falsos y las mismas condiciones sobre PostgreSQL |
| `SmtpEmailSender` | Contra **Mailpit** real en un contenedor: asunto, destinatario, cabeceras `List-Unsubscribe` |
| Baja: token válido, manipulado, de otra categoría, `GET` sin efecto, `POST` sin CSRF | MockMvc |
| Las tablas nuevas están exportadas y en `MigrationRules` y ADR-0027; los registros no llevan la dirección | Pruebas guardianas existentes |

## 9. Fuera de alcance

Rebotes y quejas del proveedor (TD-059), resúmenes periódicos (*digest*), HTML con plantilla (TD-060). Los avisos del sub-paso 4 y su agrupado ya están construidos (§12, TD-061).

## 10. Construido y probado (1-dic-2026)

| Qué | Dónde |
|---|---|
| Migración `V20261201120000__auth_create_notifications` (tres tablas) | `auth-module`; en `MigrationRules`, ADR-0027 y la exportación de datos |
| `recordaccountcontact`, rama `EMAIL_CHANGED` de `handleclavariswebhook` | `RecordAccountContactServiceTest`, `HandleClavarisWebhookServiceTest`, `ClavarisWebhookParserTest`, `ClavarisWebhookIntegrationTest` (webhook firmado, sin dirección en la bandeja) |
| Copia en el login y anonimización | `AccountProvisioningSuccessHandlerTest`, `JdbcAccountContactRepositoryTest`, `JdbcAccountDeletionRepositoryTest` |
| `EmailSenderPort`, `SmtpEmailSender` | `EmailMessageTest`; `SmtpEmailSenderTest` contra Mailpit real (tope por minuto incluido) |
| `sendnoticeemail`, consumidor, entregas | `SendNoticeEmailServiceTest`, `JdbcNotificationRepositoryTest`, `JdbcCompanyRepositoryTest` |
| Preferencias (API y pantalla) y baja de un clic | `NotificationPreferencesApiIntegrationTest`, `NotificationPreferencesServicesTest`, `HmacUnsubscribeTokensTest` |
| De punta a punta: aviso → bandeja → correo en Mailpit → baja → no más correo | `NotificationsIntegrationTest` |

Validación contra Clavaris real: ver §11.

## 11. Validación contra Clavaris real (1-dic-2026)

Clavaris local aislado, JobSeeker desde el jar construido y un Mailpit; datos de prueba.

| Qué | Resultado |
|---|---|
| `id_token` real al iniciar sesión | ✅ Trae `email` y `email_verified`; se guardó `account_contacts` con el correo y `verified = true` (después de marcar la cuenta verificada en Clavaris; antes, `false`) |
| Aviso → bandeja → consumidor → SMTP → Mailpit | ✅ Entregado en segundos por el planificador real (`SENT`, 1 intento); asunto, remitente, texto y enlace a `/app/home` correctos |
| Cabeceras `List-Unsubscribe` y `List-Unsubscribe-Post` | ✅ Presentes, con la ficha firmada |
| Baja: `GET` sin cambios, `POST` sin sesión ni CSRF, ficha manipulada | ✅ 200 sin cambiar nada; 200 y la categoría apagada; 400 |
| Aviso posterior de la categoría apagada | ✅ `SKIPPED/OPTED_OUT`, sin correo |
| Registros del servidor | ✅ Sin errores ni direcciones |

**No validado contra Clavaris real:** `account.email_changed`. Cambiar el correo en Clavaris exige su propio correo de confirmación, que su proveedor aún no envía en este entorno. El cuerpo se tomó de lo observado en el spike (`06-spike-contrato-clavaris.md`, addendum 13: `email` es el nuevo, `previousEmail` el anterior) y la prueba de integración envía una entrega firmada con esa forma.

## 12. Sub-paso 4 — Cambios de estado de una postulación (3-dic-2026)

- **Disparador:** el evento `ats.application_status_changed`, que `ats` ya publica en la misma transacción de cada cambio (etapa, decisión, reapertura, retiro).
- **Quién avisa:** `ats`, con el caso de uso `notifyapplicationupdate` y su consumidor (`ats-application-update-notice`). Lee la postulación actual y pide a `auth` el aviso `APPLICATION_UPDATED` por el puerto que ya usa para las invitaciones.
- **No se avisa** lo que hace el propio candidato: el retiro (`WITHDRAWN`). Postular publica otro evento y tampoco avisa.
- **Una vez por evento:** se marca en `processed_events` en la misma transacción que el aviso, porque la bandeja entrega al menos una vez.
- **Contenido:** el aviso es genérico, «Hay novedades en una de tus postulaciones», sin la vacante, la etapa ni el motivo (BR-TRACK-03). El detalle está en el tracker.
- **Categoría:** `APPLICATIONS`; se puede apagar y lleva baja de un clic. El correo sale por el mismo camino del sub-paso 3.
- **Bandera:** `application-update-notices` (ADR-0033), por la cuenta del candidato. Apagada, no se crea ni el aviso dentro de la aplicación. Nace en `OFF`.
- **Agrupados (4-dic-2026, TD-061):** varios movimientos seguidos ya no producen un correo cada uno. Mientras haya un `APPLICATION_UPDATED` **sin leer** creado dentro de la ventana `jobseeker.auth.notifications.group-window` (`NOTIFICATIONS_GROUP_WINDOW`, una hora por defecto, `0s` no agrupa), `NotifyAccountService` no crea otro aviso, y sin aviso no hay correo. Como el texto es genérico («hay novedades»), el segundo no diría nada nuevo. Al leer los avisos o pasada la ventana, el siguiente cambio vuelve a avisar. Solo agrupa ese tipo (`NoticeType.grouped()`); las invitaciones y las solicitudes de información siempre avisan. Dos eventos exactamente simultáneos pueden crear dos avisos: es el comportamiento anterior, y no se bloquea por ello. Se eligió frente a un resumen periódico (*digest*) porque no necesita un planificador ni retrasa el primer aviso.
- **Validado en el entorno local con Clavaris real y Mailpit (3-dic-2026):** la candidata postuló desde la pantalla; el operador puso la bandera en piloto con ella desde `/app/operator/feature-flags`; el reclutador movió la postulación a entrevista desde el pipeline. Se creó el aviso `APPLICATION_UPDATED`, la entrega quedó `SENT` y llegó el correo «JobSeeker: hay novedades en una de tus postulaciones», con la baja de la categoría `APPLICATIONS`. Sin errores en el servidor.

## 13. Retención del registro de entregas (9-dic-2026, TD-080)

`notification_deliveries` guarda una fila por aviso y canal con un identificador de cuenta (a través
del aviso) y no tenía purga. Ahora `PurgeNotificationDeliveriesUseCase` borra las entregas **cerradas**
(`SENT` o `SKIPPED`) cuya última actualización supera `jobseeker.auth.notifications.delivery-retention`
(90 días por defecto); las `PENDING` nunca se tocan, por viejas que sean, porque siguen esperando a la
bandeja. Corre una vez al día (`NotificationDeliveriesRetentionJob`, 3:20), por tandas de
`delivery-purge-batch-size` (1000) y con un tope de `delivery-purge-max-batches` (50) por pasada, y se
apoya en el índice parcial `idx_nd_closed_updated`.

Los **90 días son una propuesta**: el plazo definitivo es una decisión de producto y de privacidad y
debe quedar escrito en la política de privacidad (`docs/06-operational/privacy-policy.md`, borrador sin
revisión legal) antes de publicarla. Cambiarlo es cambiar la configuración, no el código.

