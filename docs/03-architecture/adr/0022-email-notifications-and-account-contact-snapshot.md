# ADR-0022: Notificaciones por correo con Resend y copia del correo de la cuenta
## Sistema Inteligente de Análisis de Compatibilidad CV-Vacante con CRM de Postulaciones

| Campo | Valor |
|---|---|
| **Estado** | ✅ Aprobado — 1-dic-2026, por el responsable del proyecto (el proveedor Resend, el canal SMTP y la copia del correo los decidió el mismo día) |
| **Versión** | 1.0 |
| **Fecha** | Diciembre 2026 |
| **Documento relacionado** | TD-054, BR-ACCT-16, BR-TRACK-02, BR-FUP-04, BR-ELIG-09, BR-DATA-01, BR-DATA-05, REQ-P-01, ADR-0013, ADR-0016, ADR-0020, ADR-0027, `data-model.md` §4.1 |

---

## Contexto

Los avisos de hoy (`account_notices`) solo se ven dentro de la aplicación: quien pierde a su respaldo o recibe invitaciones no se entera hasta que entra. Además el seguimiento de postulaciones, las solicitudes de información y las invitaciones (BR-TRACK-02, BR-FUP-04, BR-ELIG-09) piden un canal que no existe.

JobSeeker **no guarda el correo de nadie**: la identidad es de Clavaris (`data-model.md` §4.1). Para escribirle a una persona hay que decidir de dónde sale su dirección. Clavaris solo la entrega por cuenta en `GET /api/v1/admin/accounts/{id}/profile`, protegido por el scope `platform:accounts:profile:write`, que también permite **modificar** nombre y teléfono de cualquier cuenta: darlo a JobSeeker rompería el mínimo privilegio (ADR-0020, regla 13).

El responsable pidió además que JobSeeker conserve siempre una copia de los datos de contacto, para seguir operando si Clavaris cae o deja de funcionar.

## Decisión

1. **Proveedor: Resend, por SMTP.** El mismo camino que Mailpit en desarrollo (`MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM`): en local y en CI se prueba el adaptador real contra Mailpit y solo cambian las variables. Se registra la dependencia `spring-boot-starter-mail`. La dirección de envío exige un dominio propio verificado en Resend (SPF y DKIM), distinto del de Clavaris; sale de las entradas de ADR-0026.
2. **Copia del correo de la cuenta (`account_contacts`, de `auth`).** Una fila por cuenta con `email`, `email_verified` y `source_occurred_at`.
   - **Se escribe al iniciar sesión**, desde las reclamaciones `email` y `email_verified` del `id_token` (ya se piden con el scope `email`).
   - **Se actualiza con `account.email_changed`**, cuyo cuerpo trae ambas direcciones y solo se emite tras confirmar la nueva. El receptor aplica el cambio **en el mismo proceso** y descarta el cuerpo: la dirección nunca entra en la bandeja de salida ni en un registro (ADR-0016, decisión 11).
   - **El más reciente gana**: un evento solo reemplaza lo guardado si su `occurredAt` es posterior a `source_occurred_at`, así un evento desordenado no devuelve una dirección vieja.
   - **No se lee de Clavaris en vivo**, así que enviar no depende de que Clavaris esté arriba.
3. **Solo se escribe a direcciones verificadas.** Sin `email_verified = true` no se envía: registrarse con el correo de otra persona no puede convertirse en una forma de mandarle mensajes. Es configurable para desarrollo (`jobseeker.auth.notifications.require-verified-email`, por defecto verdadero).
4. **El envío sale de la bandeja de salida (ADR-0016).** Un aviso nuevo genera un evento sin datos personales (identificador del aviso); un trabajador con `SKIP LOCKED` lo toma, lee la dirección de `account_contacts`, la envía por el puerto de correo y registra el resultado en `notification_deliveries` (aviso, canal, estado, intentos; **sin cuerpo ni dirección**). Es *at-least-once*, con envío idempotente por (aviso, canal) y reintentos con espera. Sin dirección verificada, el envío termina como `SKIPPED` sin reintentar.
5. **Puerto y adaptador.** `EmailSenderPort` en `common.application` con un adaptador SMTP en `app`, igual que el almacén de archivos (ADR-0021). Los módulos no conocen SMTP.
6. **Contenido mínimo.** El correo dice que hay una novedad y enlaza a la aplicación; nunca lleva puntajes, salario, texto del CV ni datos de otra persona. Va en español, con la plantilla de Thymeleaf del propio módulo. Cada correo opcional lleva un enlace de baja firmado de un clic y la cabecera `List-Unsubscribe`.
7. **Preferencias.** Por categoría, activas por defecto: `ACCOUNT` (respaldo, empresa), `APPLICATIONS` (estados, solicitudes de información), `INVITATIONS`. Los avisos que la persona necesita para no perder algo de la cuenta (eliminación pendiente, cambio de pertenencia) no se pueden apagar. Lo no enviado por una preferencia sigue visible dentro de la aplicación.
8. **Primera entrega:** los avisos que ya existen (`NoticeType`) y TD-054. Después, por el mismo mecanismo: estados de postulación, solicitudes de información e invitaciones.
9. **Ciclo de vida de los datos.**
   - Al anonimizar una cuenta se borra su fila de `account_contacts` (BR-DATA-05) y sus preferencias; `notification_deliveries` conserva el aviso y el estado sin dirección.
   - La exportación de datos incluye la copia del correo y las preferencias.
   - La política de privacidad nombra a Resend como encargado del tratamiento y la transferencia a su infraestructura (revisión legal pendiente, TD-052).
10. **Observabilidad.** `jobseeker_notifications_email_total{result}` (`sent`, `skipped`, `failed`), pendientes y antigüedad del más viejo en la bandeja; registros con `traceId` y sin dirección (BR-DATA-01).

## Alternativas descartadas

| Alternativa | Por qué no |
|---|---|
| Leer el correo de Clavaris al enviar con `profile:write` | La clave podría modificar los datos de todas las cuentas; rompe el mínimo privilegio |
| Esperar un scope de solo lectura en Clavaris | Bloquea el envío hasta un cambio en otro repositorio, y no cumple que JobSeeker opere con Clavaris caído |
| API HTTP de Resend | Local usaría un adaptador distinto al de producción (Mailpit solo habla SMTP). Se reabre si hacen falta rebotes o idempotencia del proveedor |
| Guardar el correo solo del último inicio de sesión | Quien cambia su correo sin volver a entrar recibiría mensajes en la dirección vieja |

## Consecuencias

- **Enmienda a `data-model.md` §4.1 y a la descripción de `auth` en las instrucciones del proyecto:** `accounts` seguía sin correo; ahora `account_contacts` lo guarda como copia, con Clavaris como fuente. Se actualiza al implementar.
- Una dirección guardada es un dato personal más: entra en la anonimización, la exportación, la política de privacidad y las pruebas de datos personales.
- Sin dominio verificado no hay envío real; el adaptador funciona ya contra Mailpit. El plan gratuito de Resend limita los envíos por día y por mes (cifras por confirmar al contratar); el trabajador respeta un tope configurable y deja el resto en cola.
- **No cubierto:** rebotes y quejas (con SMTP no hay avisos del proveedor; se registra como deuda), resúmenes periódicos (*digest*) de REQ-P-01, SMS y *push*, y correos de marketing.
- La verificación de reclutadores por correo corporativo (ADR-0029) queda como mejora posterior sobre este mismo canal.

## Acciones derivadas

- Un TDD de notificaciones (por escribir al aprobar este ADR) y sus sub-pasos: (1) `account_contacts` con inicio de sesión y `account.email_changed`; (2) puerto, adaptador SMTP y trabajador; (3) avisos de `auth` por correo y baja; (4) estados de postulación, solicitudes e invitaciones.
- Cada entorno: dominio verificado en Resend, clave de API como `MAIL_PASSWORD` (usuario `resend`) y `MAIL_FROM`; entran en las entradas de ADR-0026.
- Cerrar TD-054 al llegar el sub-paso 3.
