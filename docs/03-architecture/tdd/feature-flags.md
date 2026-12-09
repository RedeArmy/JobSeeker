# TDD — Banderas de funcionalidad
## Sistema Inteligente de Análisis de Compatibilidad CV-Vacante con CRM de Postulaciones

| Campo | Valor |
|---|---|
| **Estado** | 🟡 En revisión — ADR-0033 aprobado el 3-dic-2026 |
| **Versión** | 1.0 |
| **Fecha** | 3-dic-2026 |
| **Documentos relacionados** | ADR-0033, REQ-P-10, ADR-0027, ADR-0029, BR-DATA-01, REQ-C-05 |

---

## 1. Qué cubre

El mecanismo de banderas de ADR-0033 y su primera bandera, `application-update-notices` (avisos de cambios de estado de una postulación, `tdd/notifications.md` §12). La segunda, `application-questions` (08-dic-2026), deja configurar las preguntas de postulación de una vacante (`tdd/job-module.md` §10.9).

## 2. Piezas

| Pieza | Dónde |
|---|---|
| `FeatureFlagsPort`, `FeatureFlagState` | `common.application.features` |
| Tablas `feature_flags` y `feature_flag_accounts`, sin claves foráneas (son de `app`, ADR-0027) | `app`, migración `V20261203100000__app_create_feature_flags` |
| `JdbcFeatureFlagStore` (lectura y cambios) y `CachedFeatureFlags` (el puerto, con caché) | `app.infrastructure.features` |
| `FeatureFlagCatalog`: el nombre y la descripción de cada bandera que el código pregunta | `app.infrastructure.features` |
| API `/api/v1/admin/feature-flags` y pantalla `/app/operator/feature-flags` | `app.infrastructure.features` |

## 3. Reglas

- **Estados:** `OFF`, `PILOT` (solo las cuentas de la lista) y `ON`. `isEnabled(flag)` solo es verdadero con `ON`; `isEnabledFor(flag, cuenta)` también con `PILOT` y la cuenta en la lista.
- **Desconocida = apagada.** Una bandera que la tabla no tiene responde falso y se avisa una vez en el registro.
- **Nombres:** minúsculas, dígitos y guiones, de 3 a 60 caracteres. La migración siembra cada bandera del catálogo en `OFF`, y una prueba exige que catálogo y tabla coincidan.
- **Caché:** el estado de todas las banderas y sus listas se lee de una vez y se guarda `jobseeker.features.cache-ttl` (5 s). Un cambio desde esta instancia la invalida **al confirmar su transacción**, no antes, para que una lectura concurrente no guarde el valor anterior. Si la lectura falla, se conserva el último estado conocido; si nunca se leyó, todo está apagado.
- **Cambios:** solo operadores (`OperatorPolicyPort`); para los demás la API y la pantalla responden `404`. Cambiar el estado o la lista de una bandera audita `FEATURE_FLAG_CHANGED` con la bandera y el valor nuevo. Repetir el mismo estado no cambia nada ni se audita.
- **Rutas:**
  - `GET /api/v1/admin/feature-flags` lista todas las banderas.
  - `PUT /api/v1/admin/feature-flags/{name}` con `{"state"}` cambia su estado.
  - `PUT` y `DELETE /api/v1/admin/feature-flags/{name}/accounts/{accountId}` añaden o quitan una cuenta del piloto.
  - La pantalla hace lo mismo con formularios y CSRF.
- **Datos personales:** la lista de un piloto lleva identificadores de cuenta: sale en la exportación de datos (`featurePilots`). No lleva datos personales y no se borra al anonimizar (ADR-0033).
- **Métrica:** `jobseeker_feature_flag_state{flag}` con 0 (`OFF`), 1 (`PILOT`) o 2 (`ON`), para ver en Grafana qué está encendido.

## 4. Cómo se usa una bandera

1. Añadir el nombre y su descripción a `FeatureFlagCatalog` y una migración que la siembre en `OFF`.
2. En el adaptador o el caso de uso que la necesite, preguntar por `FeatureFlagsPort`. Que la pregunta viva en un solo sitio: el punto de entrada de la función.
3. Encenderla en `PILOT` para la cohorte y luego en `ON`.
4. Validada, borrar la pregunta del código y luego la fila.

## 5. Pruebas

| Qué | Cómo |
|---|---|
| Estados, piloto, desconocida = apagada, caché, último estado conocido ante un fallo | Unidad, con reloj y almacén falsos |
| Almacén JDBC: leer, cambiar, añadir y quitar cuentas | PostgreSQL 17 real (ADR-0032) |
| El catálogo y la migración coinciden | Prueba guardiana contra el esquema migrado |
| API y pantalla: operador cambia y queda auditado; otro recibe `404`; CSRF; nombre o estado inválidos | Contexto completo con MockMvc |
| Exportación y propiedad de las tablas | Las pruebas guardianas existentes |

## 6. Validación en el entorno local (3-dic-2026)

Con Clavaris real: el operador cambió `application-update-notices` a `PILOT` y añadió una cuenta desde la pantalla (con CSRF). Los dos cambios quedaron auditados sin la cuenta del piloto, y el aviso salió solo para esa cuenta.

