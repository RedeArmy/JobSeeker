# ADR-0035: Descubrimiento con identidad, empleador actual y exclusiones
## Sistema Inteligente de Análisis de Compatibilidad CV-Vacante con CRM de Postulaciones

| Campo | Valor |
|---|---|
| **Estado** | ✅ Aprobado con condiciones — 11-dic-2026, a solicitud del responsable del proyecto, tras la revisión técnica senior del 11-dic-2026 (asistida por IA, mismo mecanismo que los ADR-0017, 0019 y 0030; informe en `docs/03-architecture/adr-review-2026-12.md`). **Condiciones:** ~~TD-082 cerrado~~ (**cumplida el 12-dic-2026**, TD-R90: barrido iterativo ya aplicado y *recall* medido con filtros restrictivos; falta repetir la medición con las subconsultas reales de exclusión) antes de encender `talent-discovery-identity`; la elección de visibilidad al crear el perfil y el texto de la política de privacidad (TD-052); la enmienda 1 de ADR-0024 construida |
| **Versión** | 1.0 |
| **Fecha** | Diciembre 2026 |
| **Documento relacionado** | `tdd/direct-messaging-and-talent-discovery.md` (D1, D3 a D14, D18 a D20, D40, D48 a D58, D61, D63, D64), ADR-0017, ADR-0024, ADR-0025, ADR-0029, ADR-0030 (enmienda 1), ADR-0034, BR-DISC-01 a 16, BR-VIS-03/04/07/12/13, BR-CAND-04 a 06, BR-DATA-03 |

---

## Contexto

Los sugeridos son hoy anónimos: el reclutador ve una tarjeta enmascarada con puntaje y desglose, y el contacto se revela al postular (REQ-C-07, BR-VIS-04). El responsable decidió que el reclutador vea **nombre, perfil y puntaje** y que el candidato sea **visible con nombre por omisión** (D1, D8). Eso invierte la defensa principal contra el raspado de datos y deja a quien trabaja en una empresa con reclutadores en la plataforma expuesto a su propio empleador. Este ADR fija cómo se limita **quién ve a quién**, y es la base de la mensajería (ADR-0034).

## Decisión

### 1. La identidad sale de `cv`, nunca de `matching`

Las señales de `matching` siguen sin datos personales por diseño (ADR-0017). La vista del sugerido se compone en el adaptador de entrada: `matching` devuelve identificadores opacos y puntajes, y un puerto `CandidateIdentityPort` (adaptador hacia `cv`) aporta nombre, titular, resumen y los datos del perfil que el reclutador puede ver. **Sin foto ni contacto** hasta que el candidato postule o conteste (D9, BR-VIS-13): la foto se decide a favor de la privacidad y puede reconsiderarse con uso real.

### 2. Una sola función de elegibilidad de contacto

`ContactEligibilityPort(reclutador, candidato)` decide si el candidato **aparece** y si se le **puede escribir**, aplicando en este orden las reglas de §3 del TDD, con la primera que oculta ganando y **sin delatar** cuál fue (sin totales, contadores ni mensajes distintos):

1. descubrible apagado (solo oculta de sugeridos; quien ya lo conoce puede escribirle, D8);
2. el candidato excluyó la cuenta del reclutador (D63);
3. el candidato trabaja en la empresa del reclutador o en su empresa cliente (D3, D19);
4. el candidato excluyó a la empresa (D5);
5. el reclutador lo excluyó personalmente (D6);
6. otro reclutador de la empresa tiene un proceso activo con él (D11);
7. ya fue procesado para esa vacante (D12);
8. estado «No disponible»: aparece, en un apartado aparte (D7).

La consulta de recuperación vectorial (ADR-0017) **incorpora estos filtros en la propia consulta**, no en memoria después del *top-K*. **Pero esto solo basta con el barrido iterativo**: el índice HNSW devuelve primero sus `ef_search` candidatos y la cláusula `where` se aplica *después*, así que con filtros restrictivos (muchos excluidos, una empresa grande) la consulta devolvería menos de K resultados **y la longitud de la lista delataría el filtro**. Por eso es **condición** de este ADR cerrar TD-082 (activar `hnsw.iterative_scan = relaxed_order` local a la transacción, medir el *recall* de C1 con filtros restrictivos) **antes** de encender `talent-discovery-identity`, y subir TD-082 de S4 a S2. Además la lista **no revela cuántos hay**: se muestra un máximo fijo por página y nunca un total. Las reglas 2 a 7 se evalúan con subconsultas sobre tablas indexadas, y su costo se mide con el mismo corpus de la carga (`load-testing/`).

### 3. Empleador actual (D3, D4, D48 a D52)

- Una experiencia tiene `company_id` **opcional** (enlace a una empresa registrada que aprueba un operador, ADR-0024) y `client_company_id` opcional (D14, D19). Se añaden `schedule` (jornada) y `relationship` (relación) a `term`, que ya existe (D50).
- Si el candidato no elige empresa del catálogo, al guardar la experiencia se compara su texto **normalizado** (sin mayúsculas, acentos ni formas legales como S.A. o Ltda.) con el nombre y los **alias**, por **igualdad exacta tras normalizar, nunca por contenido parcial** («Alfa» no coincide con «Alfa Centauri»; un falso positivo escondería a alguien de una empresa que no es la suya), de cada empresa (`company_aliases`, aprobados por un operador) y, si coincide, se enlaza (D4). Un cambio de alias vuelve a evaluar las experiencias afectadas por el *outbox*.
- Un puesto está **activo** si no tiene fecha de fin o esa fecha no ha llegado (D52). La restricción se evalúa **al consultar** sobre las experiencias con `end_date is null or end_date >= current_date`, así se levanta sola sin trabajos programados. Se aplica a **cada** empresa con un puesto activo (D49, D51), y un independiente verificado cuenta como su propia empresa (D61).
- **Cambiar de puesto** es una sola operación que cierra el anterior y abre el siguiente en la misma transacción (D49); no existe un instante sin puesto.
- Las empresas, sus alias y sus dominios de correo viven en `auth` (ADR-0024, enmienda 1): este ADR **depende** de que esa enmienda exista.
- La detección puede fallar si el candidato no declara su empleo; su red de seguridad es su lista de exclusión de empresas y hay que decírselo al llenar el perfil (riesgo 2 del TDD).
- El candidato empleado en una empresa **no ve sus vacantes** (listado, búsqueda ni detalle) y **no puede postular ni escribir** a ellas, sin aviso (D3); el detalle responde `404`. **Nunca** se oculta ni cierra una postulación ya existente (D56, BR-VIS-02).

### 4. Exclusiones

- `candidate_company_exclusions` (D5): efectos 1 a 3 de §2, y la empresa no se entera.
- `recruiter_candidate_exclusions` (D6): personal de cada reclutador, no de su empresa. Además oculta **las vacantes de ese reclutador** al candidato excluido (D18); el listado y la búsqueda filtran también por reclutador. Este es el tercer mecanismo de ocultamiento de vacantes, distinto de `hideIfNotEligible` (BR-ELIG) y de la exclusión por empresa.
- La lista por cuenta de hoy (`candidate_availability_exclusions`, BR-CAND-05) pasa a **ocultar el perfil completo** a esa cuenta (D63) y sustituye a BR-CAND-05 y BR-CAND-06.
- Una exclusión nueva **no toca procesos ya abiertos** (D40, D56).

### 5. Procesos y historial de la empresa (D11, D12, D41, D57)

`ats` expone `CompanyProcessPort`: si hay un proceso activo con el candidato en la empresa, los demás reclutadores de esa empresa **no lo ven ni lo contactan** mientras dure; el candidato sí puede postular y escribir a otras vacantes (D57). Al terminar el proceso el candidato vuelve a ser visible **con su historial** para la empresa: quién lo entrevistó, las etapas, los estados y las notas internas (ADR-0036); no se vuelve a sugerir para la misma vacante. Esto cambia BR-VIS-03: los reclutadores de **una misma empresa** comparten estado e historial; entre empresas nunca. El historial se conserva mientras exista la cuenta del candidato y se anonimiza con ella (D41).

### 6. Disponibilidad (enmienda 1 de ADR-0030)

Tres estados: **Buscando activamente**, **Abierto a oportunidades** (estado inicial, D7) y **No disponible**. «No disponible» **aparece**, al final y marcado, con su puntaje; el estado ordena y avisa, nunca excluye. «Abierto a oportunidades» no tiene puntaje mínimo propio y va detrás de «Buscando activamente» con la tolerancia de ADR-0030 (D20, D58). La completitud mínima de 0,5 sigue aplicando a todos. Migración: `OPEN_TO_WORK` pasa a «Buscando activamente», `NOT_LOOKING` a «No disponible» y `UNSET` a «Abierto a oportunidades».

### 7. Visible por omisión (D8)

El candidato es **visible con nombre** salvo que apague «descubrible», que solo lo saca de los sugeridos. Al crear el perfil se le muestra la elección, su estado y la lista de exclusión, con el texto exacto de la política de privacidad (TD-052). No hay usuarios reales, así que no hay migración de consentimientos.

### 8. Candidatos guardados (D10)

`saved_candidates(recruiter_account_id, candidate_profile_id)`: personales de cada reclutador, con tope por cuenta. Un candidato guardado deja de aparecer si se activa una exclusión de las reglas 2 a 5; quien lo guardó antes **no recibe aviso**.

### 9. Experiencia y puntaje (D53, D54, D64)

- **Mismo rol o relacionado** (D53): dos experiencias simultáneas se tratan como relacionadas cuando la similitud coseno de sus *embeddings* (que ya existen, `experience_embeddings`, TD-038 parte 2) supera un umbral **provisional por modelo**, versionado en el hash de calibración; ante la duda se tratan como distintas y el desglose muestra cuál se sumó. Sus tiempos **se suman completos**.
- **Roles distintos** (D54): se muestran por separado y el tiempo solapado cuenta **una vez**, con la relevancia del que más se parece a la vacante.
- **Elegibilidad** (D64): los «mínimos de años» cuentan solo **tiempo de calendario**; la suma de relacionados afecta al puntaje, no a la elegibilidad.
- Cambiar el cálculo sube `CODE_VERSION` de `matching` y debe pasar la prueba de no empeorar el conjunto dorado (C3 y el arnés nocturno).
- Una experiencia **no admite fecha de inicio futura** y los años cuentan solo hasta hoy (D55).

### 10. Contratado → experiencia (D13, D42)

Al decidir `HIRED` en una postulación, `ats` publica un evento por el *outbox*; `cv` **propone** una experiencia (empresa de la vacante, cargo y una descripción automática) que el candidato confirma o edita antes de que entre. Se le pregunta cuáles de sus puestos activos siguen; el sistema no cierra ninguno solo (D42). La empresa cliente se añade a esa experiencia si el candidato quiere (D14).

### 11. Anti-raspado reforzado

Pasar de tarjeta enmascarada a perfil con nombre **sube el valor del raspado**. Se mantienen y refuerzan: solo `VERIFIED` por empresa o independiente verificado (ADR-0029, enmienda 1), cuota diaria de perfiles únicos, política de límite `suggestions`, auditoría de vistas con alerta de patrones atípicos y nunca contacto ni foto. La vista con identidad queda detrás de la bandera `talent-discovery-identity` (`OFF`, ADR-0033): apagada, los sugeridos siguen como hoy.

## Alternativas descartadas

| Alternativa | Por qué no |
|---|---|
| Que `matching` entregue la identidad | Rompe el diseño sin datos personales de ADR-0017 |
| Filtrar después de recuperar el *top-K* | Vacía la lista y delata el filtro por su longitud (TD-082) |
| Detectar el empleador solo por texto libre | Demasiados falsos negativos; el catálogo y los alias lo hacen explícito y auditable |
| Cerrar el puesto anterior al contratar | Un candidato puede tener varios puestos (D50); el sistema no decide por él (D42) |
| Aprobación de un operador para desbloquear al salir de una empresa | El responsable pidió que se levante solo (D3) |
| Mantener a los reclutadores de una empresa aislados entre sí | Duplicaría contactos a un mismo candidato y contradice D11 y D12 |

## Consecuencias

- **El bloque más riesgoso del paquete** (TDD §8): toca `cv`, `ats`, `matching` y `job`, que ya están probados. Se hace por pasos con la bandera apagada y la suite de regresión de sugeridos intacta.
- Hay que reescribir BR-VIS-03, 04, 07, 12 y 13, BR-DATA-03, BR-CAND-04 a 06 y BR-MATCH-06 a 09 **en el momento de construir** cada paso, no antes (`business-rules.md` lista los cambios como pendientes para no describir un comportamiento que aún no existe).
- El candidato que no declara su empleo queda expuesto a su empleador; el riesgo se acepta y se advierte en pantalla.
- Una exclusión por empresa o por reclutador **no es un aviso**: no existe forma de que la otra parte sepa que fue excluida, y la documentación lo dice.
