# TDD — Empresa, reclutador de respaldo y traspaso de vacantes
## Sistema Inteligente de Análisis de Compatibilidad CV-Vacante con CRM de Postulaciones

| Campo | Valor |
|---|---|
| **Estado** | 🟡 En revisión |
| **Versión** | 1.2 — vacantes sin gestor (BR-JOB-27, §8) e invitaciones desde la empresa nueva (BR-VIS-09 a 11, §9) |
| **Fecha** | 29-nov-2026 |
| **Documentos relacionados** | ADR-0024 (propuesto), ADR-0016, ADR-0029, BR-ACCT-12 a 17, BR-JOB-23 a 25, `tdd/account-lifecycle.md`, TD-051 |

## 1. Modelo (contexto `auth`)

| Tabla | Qué guarda |
|---|---|
| `companies` | `id`, `name` (único sin distinguir mayúsculas), `created_at` |
| `company_memberships` | Una solicitud o pertenencia: cuenta, empresa pedida (por nombre), `PENDING` → `ACTIVE` → `ENDED`, o `REJECTED`. Una sola viva (`PENDING` o `ACTIVE`) por cuenta |
| `recruiter_backups` | Quién respalda a quién y en qué empresa: `PENDING` (falta que acepte) o `ACCEPTED`. Una por titular |
| `account_notices` | Avisos dentro de la aplicación, sin datos personales |

`job_postings` gana `company_id` (la empresa activa del reclutador **al crearla**) y la tabla `job_posting_transfers` guarda cada traspaso (de quién, a quién, por qué, y si se revirtió).

## 2. Reglas

- **BR-ACCT-12** pertenencia pedida por el reclutador y aprobada o rechazada por un operador; una viva por cuenta.
- **BR-ACCT-13** respaldo: otro reclutador **activo** de la misma empresa, con la capacidad, no suspendido; no uno mismo; vale cuando acepta. Quien designa debe estar verificado (ADR-0029, enmienda 1; `422` `verification` `REQUIRED`).
- **BR-ACCT-14** salir de la empresa: el titular o un operador.
- **BR-ACCT-15** cuando un reclutador sale o pide eliminar su cuenta, se retira de las configuraciones donde era respaldo, automáticamente.
- **BR-ACCT-16** a cada afectado se le avisa y se le pide configurar otro.
- **BR-ACCT-17** al salir de la empresa se retira también su propio respaldo.
- **BR-JOB-24** traspaso: las vacantes `PUBLISHED` y `CLOSED` de la empresa pasan al respaldo aceptado y vigente; borradores y archivadas no. El tope de publicación (BR-JOB-22) no se aplica: no es publicar.
- **BR-JOB-25** el traspaso por eliminación se revierte si el titular cancela.
- **BR-JOB-23** (cambia): al anonimizar, las publicadas que sigan siendo del titular se cierran.
- **BR-ACCT-05** (se mantiene): un reclutador no ve en un pipeline su propia postulación, aunque reciba la vacante.

## 3. Casos de uso

| Módulo | Casos de uso |
|---|---|
| `auth` | `requestcompanymembership`, `reviewcompanymembership` (operador: aprobar, rechazar, retirar), `listpendingmemberships` (operador), `leavecompany`, `getmycompany` (pertenencia, colegas, respaldo y a quién respaldo), `configurebackup`, `removebackup`, `acceptbackup`, `getcompanyfortransfer` (interna), `listmynotices`, `notifyaccount` (interna) |
| `job` | `reassignownerpostings` (sustituye a `closeownerpostings`): lee el estado actual y traspasa, devuelve o cierra |

## 4. Eventos y orden

| Evento (`auth`) | Qué hace `job` |
|---|---|
| `account.deletion_requested` | Traspasa al respaldo las de la empresa |
| `account.deletion_cancelled` | Devuelve lo traspasado por eliminación |
| `account.anonymized` | Traspasa lo que quede por traspasar y cierra las publicadas restantes |
| `company.member_left` (cuenta, empresa y quién era el respaldo) | Traspasa al respaldo si sigue siendo válido; si no, cierra las publicadas de esa empresa |
| `company.member_joined` (cuenta y empresa; construido el 08-dic-2026, al aprobar una pertenencia) | Pasa a la empresa las preguntas guardadas personales de la cuenta (BR-APPQ-12, `tdd/job-module.md` §10.9). Al anonimizar, `job` borra además las personales que queden |

El consumidor es **de nivel disparado** (ADR-0016): para los tres primeros relee el estado de la cuenta en vez de fiarse del orden de llegada, así que un «pidió» que llega después de un «canceló» no traspasa nada. Cada paso es idempotente.

## 5. API y pantallas

- Reclutador: `/api/v1/me/company` (consultar, pedir, salir), `/api/v1/me/backup` (elegir, quitar), `/api/v1/me/backup-requests/{ownerId}/acceptance`, `/api/v1/me/notices`.
- Operador (404 para quien no lo es, como en ADR-0029): `/api/v1/admin/company-memberships` (pendientes), `/{accountId}/approval`, `/rejection`, `/removal`.
- Pantalla `/app/company` (en `cv`, que es quien tiene los nombres): pertenencia, colegas, respaldo, solicitudes para respaldar y salir de la empresa. El inicio muestra los avisos sin leer.

## 6. Pruebas

Casos de uso con almacén en memoria; adaptadores contra PostgreSQL 17; traspaso, devolución y cierre en `job`; y de punta a punta: aprobar dos miembros, configurar y aceptar el respaldo, pedir la eliminación (el pipeline pasa), cancelar (vuelve), salir de la empresa (pasa) y la baja del respaldo (aviso).

## 7. Acceso tras dejar la empresa (BR-JOB-26)

Decidido por el responsable el 29-nov-2026: los procesos son de la empresa que se deja.

- **Regla única** (`PostingAccess` en `job`): una vacante la gestiona su reclutador y, si es de una empresa, solo mientras sea miembro activo de ella. Pasan por ahí las ediciones, `getownedjobstate` (de la que dependen `ats` y `matching`), la consulta de la vacante y «Mis vacantes».
- **Inmediato:** se calcula en cada petición; no espera a que se entregue ningún evento.
- **Sin respaldo**, las vacantes de la empresa quedan sin gestor: las publicadas se cierran, las postulaciones se conservan y un operador puede asignarlas (§8). Si el mismo reclutador vuelve a la empresa con aprobación del operador, recupera las que nadie recibió.

## 8. Vacantes sin gestor (BR-JOB-27)

Una vacante de empresa `PUBLISHED` o `CLOSED` está sin gestor si su reclutador ya no es miembro activo o su cuenta se anonimizó (una eliminación en gracia no cuenta). El operador las lista (`GET /api/v1/admin/orphaned-postings`) y asigna una a un miembro activo y elegible de la misma empresa (`POST …/{id}/assignment`); queda en `job_posting_transfers` con motivo `ASSIGNED`, en la auditoría y como aviso para quien la recibe. Casos de uso de `job`: `listorphanedpostings` y `assignorphanedposting`.

## 9. Volver a invitar desde la empresa nueva (BR-VIS-09 a 11)

- **De dónde salen:** quienes postularon a vacantes de empresa que el reclutador gestionó y ya no (`getrecontactscope` de `job`), que además hoy son candidatos, descubribles y abiertos a trabajar para él (reglas de `cv`, sin reimplementarlas).
- **Qué ve:** nombre y titular actuales. Ni contacto ni nada del proceso anterior.
- **Invitación** (`ats`, tabla `recontact_invitations`): a una vacante publicada, que recibe y es de la empresa actual. El candidato la ve en `tracker` y recibe un aviso.
- **Aceptar es postular** (`respondinvitation` llama a `submitapplication` en la misma transacción): mismas reglas de CV y datos obligatorios, y el contacto aparece solo en el pipeline nuevo. Rechazar no crea nada, y no se puede volver a invitar a la misma vacante.
- **API:** `/api/v1/ats/past-candidates`, `/api/v1/ats/invitations`, `/api/v1/tracker/invitations` (y `…/{id}/acceptance` o `/rejection`). **Pantallas:** `/app/recontact` y `/app/invitations`.
