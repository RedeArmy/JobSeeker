# ADR-0033: Banderas de funcionalidad en una tabla propia con caché corta
## Sistema Inteligente de Análisis de Compatibilidad CV-Vacante con CRM de Postulaciones

| Campo | Valor |
|---|---|
| **Estado** | ✅ Aprobado — 3-dic-2026, a petición del responsable tras una revisión técnica (ver §«Revisión previa a la aprobación»); el mecanismo lo eligió el responsable ese día |
| **Versión** | 1.1 — corrección de la revisión del 3-dic-2026 |
| **Fecha** | Diciembre 2026 |
| **Documento relacionado** | REQ-P-10, `git-workflow.md` §4, `system-design-document.md` §9, `integration-design.md` §3, ADR-0016, ADR-0027, ADR-0029, `tdd/feature-flags.md` |

---

## Contexto

El desarrollo es *trunk-based*: lo incompleto se integra a `main` oculto tras una bandera y no en una rama larga (`git-workflow.md` §4). El mecanismo quedó como pregunta abierta en tres documentos. La revisión de arquitectura (REQ-P-10) advirtió que los perfiles de Spring no bastan para cambiar una bandera en caliente.

## Decisión

1. **Tabla propia de `app`** (`feature_flags`), con un estado por bandera:
   - `OFF`: nadie la ve.
   - `PILOT`: solo las cuentas de su lista (`feature_flag_accounts`).
   - `ON`: todos la ven.
2. **Las banderas nacen por migración, en `OFF`.** Una bandera que el código pregunta y la tabla no tiene responde apagada. Una prueba exige que toda bandera del catálogo del código exista en la tabla.
3. **Puerto compartido `FeatureFlagsPort`** en `common.application.features`: `isEnabled(flag)` (sin cuenta: solo `ON`) e `isEnabledFor(flag, account)` (`ON`, o `PILOT` con la cuenta en la lista). Los módulos preguntan por el puerto y no conocen la tabla.
4. **Caché en memoria de 5 s por defecto** (`jobseeker.features.cache-ttl`). Un cambio se ve al momento en la instancia que lo hizo y en las demás al vencer la caché. No se usa Redis: un fallo de Redis no debe apagar funciones.
5. **Solo los operadores las cambian**, por pantalla (`/app/operator/feature-flags`) y por API (`/api/v1/admin/feature-flags`), con el mismo criterio de ADR-0029: `404` para quien no lo es. Cada cambio real queda en el registro de auditoría con la bandera y el estado nuevo, sin datos personales.
6. **Una bandera es temporal.** Cuando su función queda validada para todos, se borra la pregunta del código y luego la fila, por migración. Las que se quedan son interruptores operativos y se documentan como tales.

## Alternativas descartadas

| Alternativa | Por qué no |
|---|---|
| Solo configuración por entorno | Cambiar una bandera exige reiniciar y no permite pilotos por cuenta |
| FF4J u otra librería con consola | Dependencia grande y otra interfaz web que proteger, para lo que cabe en dos tablas |
| Caché en Redis | Acopla encender una función a Redis; la caché local de pocos segundos basta con una sola instancia |

## Consecuencias

- Los pilotos con la cohorte de validación son posibles sin desplegar: se añaden cuentas a la lista de la bandera.
- Una bandera mal usada esconde código muerto; la decisión 6 y el catálogo de banderas lo acotan.
- Pertenecer a un piloto es un dato de la cuenta: sale en la exportación de datos. No se borra al anonimizar, porque solo es un identificador interno sin contenido.
- Resuelve las preguntas abiertas de `git-workflow.md` §4, `system-design-document.md` §9 e `integration-design.md` §3 (el adaptador de LLM externo usará este mecanismo).
- Cada instancia lee todas las banderas y sus listas cada 5 s. Con pilotos de decenas o cientos de cuentas es despreciable; una lista de miles de cuentas sería señal de que la bandera debe pasar a `ON`.

## Revisión previa a la aprobación (3-dic-2026)

Revisión de la decisión contra lo construido (`tdd/feature-flags.md`), a petición del responsable.

| Punto | Resultado |
|---|---|
| Apagado seguro | ✅ Desconocida, nunca leída o con la base caída sin lectura previa: apagada. Con lectura previa se conserva el último estado; una función no se enciende ni se apaga por un fallo |
| Acceso y auditoría | ✅ Solo operadores, `404` para los demás, CSRF en la pantalla, límite de escritura. El registro guarda la bandera y el estado nuevo, nunca la cuenta del piloto (BR-DATA-01) |
| Arquitectura | ✅ Puerto en `common`, tablas de `app` sin claves foráneas (ADR-0027), controladores en `adapter.in.web` (ARCH-08). Los módulos no conocen la tabla |
| Catálogo y migraciones | ✅ Toda bandera nace `OFF` por migración y una prueba compara catálogo y tabla. Las filas `test-*` son de las pruebas y la comparación las ignora |
| **«Se ve al momento en la instancia que lo hizo»** | ❌ → ✅ **Corregido:** la caché se invalidaba dentro de la transacción. Una lectura concurrente podía releer el valor anterior antes de confirmar y guardarlo otros 5 s. Ahora se invalida al confirmar |
| Entrada inválida en la pantalla | ✅ Un identificador de cuenta mal formado responde `400` sin cambiar nada; queda fijado con una prueba |
| Riesgos aceptados | Escala de las listas de piloto (ver Consecuencias); una bandera olvidada en el código es deuda que la decisión 6 obliga a retirar |

**Veredicto:** aprobar con la corrección ya aplicada.

