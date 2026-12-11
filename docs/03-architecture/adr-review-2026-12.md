# Revisión técnica senior de los ADR propuestos (11-dic-2026)
## Sistema Inteligente de Análisis de Compatibilidad CV-Vacante con CRM de Postulaciones

| Campo | Valor |
|---|---|
| **Estado** | 🟡 En revisión |
| **Versión** | 1.0 |
| **Fecha** | 11 de diciembre de 2026 |
| **Dueño del documento** | Responsable del proyecto |
| **Alcance** | ADR-0023, 0024, 0025, 0026, 0034, 0035, 0036, 0037 y las enmiendas 1 de ADR-0029 y ADR-0030 |
| **Método** | Revisión de cada ADR contra el código y la documentación vigentes, buscando contradicciones internas, hechos desactualizados, condiciones que no se pueden cumplir y riesgos sin dueño. Asistida por IA, a solicitud del responsable, igual que las revisiones de ADR-0017, 0019 y 0030 |

---

## 1. Resultado

| ADR | Veredicto | Cambios por la revisión |
|---|---|---|
| 0023 Búsqueda de vacantes | ✅ Aprobado | Se corrige una consecuencia desactualizada: la visibilidad por elegibilidad **ya** está en la consulta |
| 0024 Empresa y respaldo | ✅ Aprobado + enmienda 1 | Se añaden alias y dominios de correo de la empresa, que otros ADR necesitan |
| 0025 IA responsable | ✅ Con condiciones | Se corrige la descripción del contrafactual (exige igualdad exacta, no un umbral) |
| 0026 Despliegue | ⛔ No se aprueba | Sigue bloqueado por datos del responsable; se marca el correo como resuelto |
| 0034 Mensajería | ✅ Con condiciones | Se quita un estado que contradecía una decisión; se añaden concurrencia, `seq`, acceso y borrado físico |
| 0035 Descubrimiento | ✅ Con condiciones | **Defecto grave corregido:** el filtro dentro de la consulta no basta con HNSW; TD-082 pasa a prerrequisito |
| 0036 Notas de perfil | ✅ Con condiciones | La condición legal pasa de «proceso» a **control en código** |
| 0037 Lectura del CV | ✅ Con condiciones | Se define el trabajo asíncrono, la salida estructurada y el ciclo de vida de los datos propuestos |
| ADR-0029 enmienda 1 | ✅ Con condiciones | Se corrige una contradicción sobre guardar la dirección y se exigen dominios de empresa |
| ADR-0030 enmienda 1 | ✅ Aprobada | La prueba C3 debe cubrir los tres estados |

## 2. Hallazgos y qué se hizo

| # | Sev. | ADR | Hallazgo | Acción |
|---|---|---|---|---|
| 1 | **Alta** | 0035 | Decía que filtrar **dentro** de la consulta vectorial evita vaciar la lista. No es así: HNSW devuelve primero `ef_search` candidatos y aplica `where` después (es exactamente TD-082). Con muchas exclusiones la lista saldría corta **y su longitud delataría el filtro**, que el propio ADR prohíbe | Cerrar TD-082 (barrido iterativo y *recall* medido) pasa a **condición** antes de encender la función; TD-082 sube a S2; la lista no muestra totales |
| 2 | Media | 0034 | Definía un estado `DECLINED` que la decisión D66 elimina (rechazar es no responder) | Estado quitado; se escribe que el candidato no ve ninguna diferencia |
| 3 | Media | 0034 | Sin reglas de concurrencia: contacto y mensaje simultáneos, número de secuencia, y quién puede leer una conversación | `insert ... on conflict`, `last_seq` por actualización atómica, `404` a terceros |
| 4 | Baja | 0034 | Una conversación que los dos ocultan quedaría guardada para siempre | Borrado físico cuando ambos la ocultaron y no está congelada |
| 5 | Media | 0035 | Detección de empleador por «texto normalizado» ambigua: un contenido parcial escondería a alguien de una empresa que no es la suya | Solo igualdad exacta tras normalizar |
| 6 | Media | 0035, 0029 | Dependen de alias y dominios de correo de la empresa, que ADR-0024 no tiene | Enmienda 1 de ADR-0024 |
| 7 | Alta | 0029 enm. | Guardaba la dirección «solo como huella» pero hay que enviarle el correo, y el *outbox* no admite datos personales | La dirección vive en el desafío hasta enviar o vencer; el evento lleva solo el identificador; fila borrada al verificar |
| 8 | Media | 0029 enm. | La vía de correo exige un dominio de envío verificado que no existe en ningún entorno | Requisito operativo explícito |
| 9 | **Alta** | 0036 | La condición «revisión legal antes de encender» era solo de proceso: un operador podía encender la función | Propiedad `jobseeker.notes.legal-review-confirmed`, `false` por omisión, que impide encender las generales |
| 10 | Media | 0037 | No decía cómo corre el trabajo asíncrono ni qué pasa con los datos propuestos (PII) | Tabla de trabajos propia, salida con esquema JSON, RLS, exportación y borrado de las propuestas; el texto extraído no se guarda |
| 11 | Baja | 0025 | Decía que el arnés «falla si el delta supera un umbral»; la prueba real exige igualdad exacta | Texto corregido |
| 12 | Baja | 0023 | Una consecuencia decía que la elegibilidad «entra» en la Ola 2; ya está construida | Texto corregido |
| 13 | Info | 0026 | El punto 4 de los datos del responsable (correo) ya se resolvió con ADR-0022 | Marcado como resuelto |

## 3. Condiciones que quedan vigentes

Se verifican al construir, no antes: 0023 → TD-058; 0025 → contrafactual ampliado y retención cero; 0034 → después de 0035, revisión legal y TD-091; 0035 → TD-082 cerrado, elección de visibilidad y política de privacidad; 0036 → control de código y TD-052; 0037 → exactitud medida con el modelo real y analizador probado con archivos hostiles; enmienda de 0029 → dominio de envío verificado.

## 4. ADR-0026: por qué no se aprueba y qué falta

Faltan **cuatro de los cinco datos** que el propio ADR declara bloqueantes (proveedor y presupuesto, plan de Supabase, dominio y DNS, responsable de guardia y canal de alertas). No se pueden inventar. La topología propuesta (una VM con Docker Compose, Supabase para la base y el almacenamiento) es coherente con ADR-0001, 0021, 0027 y 0028, y no se encontró contradicción con ellos. Al aprobarlo hay que añadir lo que apareció después de su última versión: el registro de imágenes y su firma (TD-083), RLS y revocación de permisos en Supabase (TD-066) y la Secret Key de borrado por entorno (TD-057).

## 5. Lo que esta revisión no cubre

No ejecuta código ni mide nada: los ADR de la Ola 3 son diseño. La exactitud de la lectura del CV, el *recall* con filtros restrictivos y la latencia con Ollama real dependen de hardware con AVX2 que el proyecto no tiene (TD-029); por eso son condiciones de aprobación y no hechos.
