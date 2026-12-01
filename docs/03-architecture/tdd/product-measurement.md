# TDD — Medición de producto: adopción, SUS y NPS
## Sistema Inteligente de Análisis de Compatibilidad CV-Vacante con CRM de Postulaciones

| Campo | Valor |
|---|---|
| **Estado** | 🟡 En revisión — las tres decisiones de §2 las tomó el responsable el 30-nov-2026 |
| **Versión** | 1.0 |
| **Fecha** | 30-nov-2026 |
| **Documentos relacionados** | REQ-P-07, NFR-OBS-06, NFR-USA-01, NFR-ADOPT-01 y 02, BR-DATA-01 y 05, ADR-0016, ADR-0027, `prd-mvp.md` §3 |

---

## 1. Qué cubre

Lo necesario para medir tres métricas de éxito desde el primer usuario: adopción a 30 días (≥ 60 %), usabilidad SUS (≥ 72) y NPS (≥ 40). Sin herramientas de terceros y sin datos personales.

## 2. Definiciones decididas (antes de recolectar)

| Métrica | Definición |
|---|---|
| **Persona activa** | Hizo al menos una **acción con efecto** (ver §3) entre los días 24 y 30 contados desde su registro |
| **Denominador de adopción** | Cuentas registradas hace 30 días o más |
| **Operadores** | No cuentan en ninguna de las tres métricas |
| **Respuestas de encuesta** | Ligadas a la cuenta por su identificador interno (seudónimo), sin nombre ni texto libre. Al anonimizar la cuenta se borra el vínculo y la respuesta queda |
| **Invitación** | A partir de los 14 días de la cuenta, como un aviso en el inicio que se puede descartar; se vuelve a ofrecer a los 90 días. Ambos plazos configurables |

## 3. Actividad

- Una **acción con efecto** es una petición que cambia algo (`POST`, `PUT`, `PATCH`, `DELETE`) de la web o la API y que termina bien (estado menor que 400).
- Se guarda **una fila por cuenta, día (UTC) y categoría**: no la ruta, ni el contenido, ni la hora.
- Categorías: `PROFILE`, `CV`, `APPLICATION`, `POSTING`, `PIPELINE`, `INVITATION`, `COMPANY`, `ACCOUNT`.
- **No cuentan:** cerrar sesión, marcar avisos, contestar o descartar la encuesta, aceptar los textos legales, pedir la eliminación de la cuenta, probar «qué pasaría si», y lo que hacen los operadores o los webhooks.
- El catálogo es una lista explícita en `app`. Una prueba recorre **todas** las rutas que cambian algo y exige que cada una tenga categoría o esté excluida a propósito, para que una ruta nueva no quede sin medir.
- Registrar nunca rompe la petición: si falla, se anota en el log.
- La actividad **se conserva** al anonimizar la cuenta, como la auditoría y las postulaciones (BR-DATA-05): son identificadores sin datos personales, y borrarla haría subir la adopción al quitar a quien se fue.

## 4. Casos de uso (`auth`)

| Caso de uso | Qué hace |
|---|---|
| `recordactivity` | La fila del día; repetirla no cambia nada |
| `getsurveystate` | Si toca ofrecer la encuesta a esta cuenta, o por qué no |
| `submitsurvey` | Las diez respuestas SUS (1 a 5) y la de recomendación (0 a 10), juntas; como mucho una cada 90 días |
| `dismisssurvey` | No volver a ofrecerla hasta el siguiente plazo |
| `unlinksurveyresponses` | Al anonimizar la cuenta (`account.anonymized`) |
| `getproductmetrics` | Solo operadores: las tres métricas, en total, como candidato y como reclutador |

## 5. Cálculo

- **SUS:** impares `respuesta − 1`, pares `5 − respuesta`; la suma por 2.5. Se informa n, media, desviación típica e intervalo del 95 % (media ± 1.96·s/√n).
- **NPS:** % de 9 y 10 menos % de 0 a 6, con n, el reparto e intervalo del 95 %.
- **Adopción:** activas entre el total del denominador, con n e intervalo de Wilson del 95 %.
- Con pocas respuestas el intervalo es muy ancho (con n = 30, el NPS tiene unos ±26 puntos): **no se declara cumplida una meta si el intervalo la cruza**.

## 6. Datos, API y pantallas

| Tabla (de `auth`) | Contenido |
|---|---|
| `account_activity` | `account_id`, `day`, `category` |
| `survey_responses` | `account_id` (nulo tras anonimizar), `as_candidate`, `as_recruiter`, las diez respuestas, `sus_score`, `nps_score`, `answered_at` |
| `survey_dismissals` | `account_id`, `dismissed_at` |

- `/app/survey` (formulario normal) y el aviso en el inicio.
- `/app/operator/metrics` y `GET /api/v1/admin/product-metrics`: para quien no es operador, `404`.
- Configuración: `jobseeker.auth.measurement.*`.

## 7. No cubierto

- Embudos, tiempos o recorridos dentro de una sesión.
- Visitas sin acción.
- Exportar los datos en bruto: el análisis de la tesis se hace sobre la base.
