# TDD — Mensajería directa y descubrimiento con identidad
## Sistema Inteligente de Análisis de Compatibilidad CV-Vacante con CRM de Postulaciones

| Campo | Valor |
|---|---|
| **Estado** | 🟡 Requisitos del responsable (10-dic-2026) cerrados y **análisis hecho el 11-dic-2026** (§9) y ADR-0034, 0035 y 0036 **aprobados con condiciones** tras la revisión senior (`adr-review-2026-12.md`). Las reglas BR-MSG, BR-DISC y BR-NOTE siguen siendo propuestas hasta construir cada paso; no se construye nada sin cumplir las condiciones de cada ADR |
| **Versión** | 1.7 — ADR aprobados con condiciones tras la revisión senior; antes 1.6 — análisis y decisiones D65 a D78 (§9); 1.5 — D1 a D64 |
| **Fecha** | 10 de diciembre de 2026 |
| **Documentos relacionados** | `roadmap-and-release-plan.md` §5, BR-VIS-03, BR-VIS-04, BR-VIS-09 a BR-VIS-13, BR-DATA-03, BR-DATA-05, BR-CAND-04 a BR-CAND-06, BR-MATCH-06 a BR-MATCH-09, BR-TRACK-03, BR-ACCT-11, ADR-0024, ADR-0029, ADR-0030, `contact-requests-and-score-feedback.md`, `account-lifecycle.md` |

> Las secciones 1 a 8 recogen lo que el responsable decidió; no son un diseño. El **diseño** vive en los ADR-0034, 0035 y 0036 y en §9; las reglas, en `business-rules.md` §10. Los ADR están **aprobados con condiciones** (revisión senior del 11-dic-2026); las reglas siguen propuestas hasta construir.

---

## 1. Qué cubre

1. **Descubrimiento con identidad:** el reclutador ve nombre, perfil y puntaje de los candidatos sugeridos y decide si los contacta.
2. **Estados de disponibilidad** con nombres y conducta nuevos, que filtran los sugeridos.
3. **Quién no se muestra:** el empleado de la propia empresa, las exclusiones del candidato y del reclutador, y los procesos activos de la empresa.
4. **Historial de la empresa:** qué ven los demás reclutadores tras un proceso.
5. **Verificación del reclutador** ampliada (correo corporativo y aval de un colega) y la insignia de independiente.
6. **Mensajería directa** con dos entradas (la solicitud del reclutador y el botón «Mensaje directo» de la vacante) y una **lista de candidatos guardados**.
7. **Contratación → experiencia:** al contratar, el empleo se propone en el perfil del candidato.

## 2. Decisiones del responsable (10-dic-2026)

| # | Tema | Decisión |
|---|---|---|
| D1 | Reclutador → candidato | El reclutador ve **nombre, perfil y puntaje** de un sugerido para validarlo desde el inicio y decide si lo contacta para que el candidato inicie el proceso |
| D2 | Candidato → reclutador | Un botón **«Mensaje directo»** dentro de la vacante deja a un posible postulante escribir al reclutador antes de postular. El reclutador decide si abre la conversación; si la abre, ambos pueden escribirse. Si no la abre, el candidato puede postularse igual: **no es excluyente** |
| D3 | Empleador actual | El sistema **detecta** que el candidato trabaja en una empresa a partir de su perfil (una experiencia activa, D52). Mientras trabaje en ella **no se muestra** a los reclutadores de esa empresa, **no puede postular ni escribir** a sus vacantes y **no ve sus vacantes**, **sin ningún aviso**. Cuando esa experiencia deja de estar activa se desbloquea solo, sin aprobación de un operador |
| D4 | Detección | **Catálogo y texto normalizado:** al declarar un empleo el perfil sugiere empresas registradas y lo enlaza; si no elige, se compara el texto sin mayúsculas, acentos ni formas legales (S.A., Ltda.) con el nombre y los alias de la empresa que aprueba el operador |
| D5 | Lista de exclusión del candidato | Puede excluir **empresas**. Efectos: (1) no aparece en sugeridos ni búsquedas de esa empresa, (2) no ve sus vacantes, (3) sus reclutadores no pueden escribirle ni enviarle solicitudes. La empresa no se entera |
| D6 | Lista de exclusión del reclutador | Es **personal de cada reclutador**, no de la empresa: si A excluye a Luis, A no lo ve en sugeridos, pero B, de la misma empresa, sí |
| D7 | Estados | Tres estados: **«Buscando activamente»** (prioridad alta), **«Abierto a oportunidades»** (menor prioridad, D20) y **«No disponible»**: **sí aparece en los sugeridos**, con su puntaje, en un apartado aparte al final de la lista; el reclutador ve que no está disponible y puede contactarlo igual, y el candidato puede postular. **El estado ordena y avisa, no excluye.** Estado inicial al crear el perfil: «Abierto a oportunidades» |
| D8 | Visibilidad por omisión | El candidato es **visible con nombre por omisión** (opt-out). Si apaga «descubrible», **deja de aparecer en los sugeridos** y nada más: quien ya lo conoce (guardado, procesado) puede escribirle, y él puede postular a cualquier vacante. Para no recibir mensajes están el bloqueo y las exclusiones (D5, D63) |
| D9 | Contacto | El correo, el teléfono y los enlaces se ven **solo cuando el candidato postula** (BR-VIS-13); hablar por la mensajería no los revela |
| D10 | Lista de guardados | Entra en este desarrollo: el reclutador guarda candidatos desde sugeridos y procesos. No es condición para contactar a un «No disponible» (D7) |
| D11 | Proceso activo | Mientras un reclutador de la empresa procesa a un candidato, **ningún otro reclutador de esa empresa** lo ve en sugeridos ni puede contactarlo |
| D12 | Proceso terminado | El candidato vuelve a ser visible para los reclutadores de la empresa **con el historial**: quién lo entrevistó, las etapas, los estados y **las notas internas** (D38), que son para los reclutadores. Hoy `ats` no tiene notas de proceso: las internas de D38 son las que se construyen. No se vuelve a sugerir **para la misma vacante**; para otras vacantes de la empresa sí aparece |
| D13 | Contratado | Se **propone** la experiencia en el perfil del candidato con una descripción automática; **él la confirma** o la edita antes de que entre. Su empleo actual anterior no se cierra solo: se le pide confirmar la fecha de salida |
| D14 | Agencias | Todo se mide contra **la empresa del reclutador**. El candidato puede añadir además la **empresa cliente** a esa experiencia; si no, solo consta la agencia (o la empresa directa) |
| D15 | Botón «Mensaje directo» | Dos controles: un interruptor **por vacante** (**desactivado por omisión**) y, con el botón visible, la decisión **por cada mensaje recibido** de abrir o no la conversación. Mientras no la abre, el candidato solo ha enviado un primer mensaje |
| D16 | Mensaje de contacto | El mensaje con que el reclutador contacta a un sugerido es el primer mensaje de la conversación (no se llama «nota»: las notas son de perfil, D30); cuando el candidato **responde**, la conversación queda abierta en ambos sentidos sin que tenga que postular. Postular es independiente y el contacto sigue revelándose solo al postular (D9) |
| D17 | Dónde vive | Módulo propio **`messaging`**, con su ADR (la tabla de módulos está cerrada) |
| D18 | Exclusión personal del reclutador | Además de no verlo en sugeridos ni poder contactarlo (D6), **las vacantes de ese reclutador se ocultan** al candidato excluido (listado, búsqueda y detalle, como en D5). El candidato no se entera. Cambia BR-VIS-07 y exige filtrar el listado y la búsqueda también por reclutador |
| D19 | Empresa cliente | La empresa cliente que el candidato declara **cuenta como empleador actual** (D3): no lo ven ni postula en ella |
| D20 | «Abierto a oportunidades» | **Sin puntaje mínimo propio**, solo menor prioridad: va detrás de «Buscando activamente» a puntaje similar. La completitud mínima de ADR-0030 (0.5) sigue aplicando a todos |
| D21 | Verificación del reclutador | **Enmienda ADR-0029.** Un operador aprueba la **empresa** (ADR-0024); cada reclutador se verifica **por correo corporativo** del dominio de la empresa (con un correo de verificación; los dominios genéricos no valen) o **por el aval de un colega ya verificado**. El primer reclutador de una empresa nueva se verifica por correo o lo revisa un operador. La verificación tiene insignia visible, y es lo que permite configurar el respaldo (ADR-0024) |
| D22 | Aval | Un colega verificado **por correo corporativo o por un operador** avala hasta N personas (configurable); queda registrado quién avala a quién; si el avalista pierde la verificación, los avalados pasan a revisión; un avalado no avala a otros hasta tener su propia verificación por correo o por operador |
| D23 | Independientes y freelancers | Insignia distinta, **«Independiente verificado»**: un operador revisa identidad y actividad (documento y perfil público). Contacta como los demás (un mensaje; la conversación abre si el candidato responde) con **cuota menor** (por ejemplo 10 contactos al día), **sin escribir a «No disponible»** y sin avalar a otros. Las startups con dominio propio usan la vía de empresa (D21) |
| D24 | Retención | Los mensajes **no caducan**: quedan en la bandeja hasta que el usuario los elimine o la cuenta deje de existir. Al exportar sus datos el candidato recibe sus mensajes, **no las notas internas** de los reclutadores |
| D25 | Borrado de cuenta | Si una cuenta se elimina, **la conversación se borra para ambos** |
| D26 | Adjuntos | **Sin adjuntos** en esta ola: solo texto y enlaces. El CV ya viaja con la postulación |
| D27 | Límites (configurables) | Candidato: 1 mensaje hasta que el reclutador abra y máx. 10 conversaciones nuevas al día. Reclutador: máx. 30 contactos nuevos al día, de ellos 5 a «No disponible». Se mantiene la cuota de perfiles únicos de ADR-0029 |
| D28 | Bloqueo y reporte | Cualquiera puede **bloquear** (silencioso) y **reportar**. Un operador solo lee conversaciones reportadas y queda auditado (REQ-P-04) |
| D29 | Entrega sin SPA | Sondeo de HTMX cada 15 s **solo con la conversación abierta**, y aviso por correo con el *outbox* y las preferencias de ADR-0022. Sin conexiones abiertas (un solo proceso) |
| D30 | Notas de perfil | Un reclutador deja **notas fijadas al perfil** de un candidato (por ejemplo, «dice nivel C1 de inglés pero en el proceso se determinó B1»). Son **solo para reclutadores**: el candidato no las ve. No son mensajes y son distintas de las notas internas del proceso de una postulación |
| D31 | Dos clases de nota | Por nota se elige: **general** (la ven reclutadores verificados de cualquier empresa que ya pueden ver ese perfil; D3 a D6 siguen aplicando) o **interna** (solo la empresa del autor, D38). Solo la general se rige por D32 a D37 |
| D32 | Quién escribe | Cualquier reclutador verificado que **procesó o evaluó** al candidato (una postulación o proceso real con él), sea cual sea la empresa o la vacante, y puede añadir una nota nueva cada vez que lo evalúa |
| D33 | Autor visible | En una nota de alcance amplio se ve la **empresa y la fecha**, no el nombre. En las de empresa, los colegas ven el nombre. El operador siempre puede ver el autor |
| D34 | Corrección por historial | Las notas **generales no se editan**: se corrige **añadiendo una nota nueva**. Cualquier reclutador que procesó o evaluó al candidato, de cualquier empresa y también en otra vacante meses después, puede añadir la suya (A anota inglés B2 y meses después B anota C1). Se muestran **todas**, de la más reciente a la más antigua; la antigua sirve de historial. La nota **no modifica el perfil** del candidato: él mantiene el nivel que declaró |
| D35 | El candidato no las ve | **Decisión del responsable:** el candidato no puede ver ni disputar las notas de perfil. Lo que sí hay: reportar una nota (por reclutadores) y que un operador la retire |
| D36 | Privacidad de la mensajería | Los mensajes son privados entre quienes conversan; **nadie más los ve en el sistema** (ni colegas, ni el respaldo, ni el operador). Solo un operador puede leer una conversación **reportada** (D28), con auditoría. Esto vale para todo el módulo |
| D37 | Vigencia de las notas generales | A los **90 días** de creada (configurable por el sistema, no fijo en código) una nota general pasa a estado **«no actualizada»**: sigue visible con esa etiqueta, atenuada y con su fecha, para dejar claro que no refleja un estado vigente y no pesar en el candidato. Cuenta desde la fecha de cada nota y no se renueva al añadir otra. Se elimina con la anonimización de la cuenta del candidato (BR-DATA-05) |
| D38 | Notas internas | La nota interna se guarda dentro de la empresa; la ven, **modifican y eliminan** los reclutadores de esa misma empresa, **no caduca** y no la ve ninguna otra empresa ni el candidato. Forma parte del historial del proceso (D12) |
| D39 | Pruebas de abuso | Una conversación **reportada** se congela, visible solo para un operador, **90 días** (configurable) aunque una cuenta se elimine, y luego se borra. La política de privacidad lo dice. Es la excepción a D25 |
| D40 | Exclusiones y procesos abiertos | La exclusión del candidato (D5) o del reclutador (D18) **no toca los procesos ya abiertos**: solo impide los nuevos |
| D41 | Historial de la empresa | Se conserva mientras exista la cuenta del candidato y se anonimiza con ella (BR-DATA-05) |
| D42 | Puestos anteriores al contratar | Al confirmar el empleo nuevo (D13) se le pregunta cuáles de sus puestos activos siguen (D50); el sistema no cierra ninguno solo |
| D43 | Insignias | Tres: **Empresa verificada**, **Independiente verificado** y **sin verificar**. Solo las dos primeras ven sugeridos y escriben (ADR-0029); la insignia se ve en el perfil del reclutador y en su mensaje |
| D44 | Contenido de las notas generales | Solo **hechos observados en un proceso** (por ejemplo nivel de idioma o verificación de un dato), sin opiniones personales ni datos protegidos (salud, religión, edad, etc.), de **500 caracteres** como máximo. Un operador retira cualquiera que lo incumpla |
| D45 | Retiro de una nota general | El autor puede **retirar la suya**: desaparece para los demás y el operador conserva el registro |
| D46 | Reclutador que deja la empresa | Sus conversaciones siguen con él (D36) y el candidato puede seguir escribiéndole, pero ve un aviso de que **ya no pertenece a esa empresa**; el reclutador ya no puede vincular la conversación a una vacante. Si pierde su verificación, la conversación queda en solo lectura |
| D47 | Contenido de los mensajes | Nunca aparece en logs (BR-DATA-01), ni entra al matching ni a los embeddings, ni a métricas o trazas |
| D48 | Cambio de puesto o de empresa | El candidato actualiza su experiencia como en LinkedIn: puede **cambiar de empresa** o **cambiar de puesto dentro de la misma empresa**. Cada puesto es su propia experiencia, y el cambio se ve en el perfil y se refleja en el puntaje (cada experiencia se compara por separado con la vacante, TD-038 parte 2) |
| D49 | Restricción con varios puestos | La restricción de D3 sigue mientras **cualquier puesto de esa empresa** esté activo (D52): cambiar de puesto en la misma empresa **no desbloquea** sus vacantes. La acción «cambiar de puesto» cierra el puesto anterior y abre el nuevo **en una sola operación**, para que no quede un instante sin puesto abierto. Se desbloquea cuando termina el último puesto de esa empresa. **Precisión (12-dic-2026):** no hay un botón ni una operación «cambiar de puesto»; como en LinkedIn, actualizar la experiencia en el perfil es el cambio |
| D50 | Varios puestos activos a la vez | El candidato puede tener **más de un puesto activo**: por ejemplo empleado en X y además fundador de su *startup*, o un puesto de medio tiempo, nocturno o de vacaciones. Cada puesto se describe con **tres datos separados**: **término** (indefinido, temporal, contrato temporal, vacacionista; construido), **jornada** (completa, media, nocturna) y **relación** (empleado, fundador o cofundador, independiente), estos dos en la Ola 3 |
| D51 | Restricción con varios empleadores | D3 se aplica a **cada** empresa donde tenga un puesto activo, sea cual sea el tipo, incluida la propia. Cerrar uno no desbloquea los demás |
| D52 | Puesto temporal o por contrato | El candidato puede ponerle una **fecha de fin futura** y elige cómo se muestra: **Temporal** (valor por omisión al poner una fecha futura), **Contrato temporal** o **Vacacionista** (el **término** de D50, construido el 10-dic-2026, `cv-module.md`). Un puesto está **activo** si no tiene fecha de fin o si esa fecha no ha llegado: la restricción de D3 sigue hasta entonces y se levanta sola después |
| D53 | Puestos simultáneos relacionados | Si dos puestos activos a la vez son **del mismo rol o relacionados**, sus tiempos **se suman completos** en el puntaje (2 años y 7 meses simultáneos cuentan 2 años y 7 meses). Un año a medio tiempo vale lo mismo que uno completo |
| D54 | Puestos simultáneos distintos | Si son **roles distintos** (por ejemplo desarrollador y líder técnico), se **muestran por separado**, cada uno con su tiempo, en el perfil y en el desglose del puntaje |
| D55 | Fechas futuras | Una experiencia **no admite fecha de inicio futura**. La de fin sí puede serlo (D52), pero **los años cuentan solo hasta hoy**. Sin fecha de fin es el puesto actual |
| D56 | El proceso nunca se oculta | D3, D5, D11 y D18 filtran sugeridos, vacantes y contactos **nuevos**. Nunca ocultan ni cierran una postulación que ya existe (BR-VIS-02), tampoco si el candidato empieza a trabajar en esa empresa o es contratado por ella (amplía D40) |
| D57 | Alcance de D11 | Restringe lo que **inician los demás reclutadores** de la empresa (sugeridos, guardados, mensajes). El candidato puede postular y escribir a otras vacantes de la empresa |
| D58 | «Puntaje similar» (D20) | La misma tolerancia de desempate de ADR-0030 (1 punto, configurable) |
| D59 | Antes de que haya respuesta | El reclutador envía **un solo** mensaje de contacto hasta que el candidato responda, igual que el candidato en D27 |
| D60 | Eliminar mensajes (D24) | Lo que un usuario elimina desaparece **de su bandeja**; la otra parte conserva la suya. Solo el borrado de cuenta (D25) elimina para ambos |
| D61 | Independientes y empresa | Un independiente verificado cuenta como **su propia empresa** para D11, D12 y D38. No hay empleador que detectar (D3) |
| D62 | Notas internas: quién escribe | Cualquier reclutador verificado de la empresa; los requisitos de D32 a D37 y D44 a D45 son solo de las generales |
| D63 | Exclusión por cuenta | La lista por cuenta (hoy BR-CAND-05) pasa a **ocultar el perfil completo** a esa cuenta, con los tres efectos de D5: no aparece, no ve sus vacantes y no le escriben. Sustituye a BR-CAND-05 y BR-CAND-06 |
| D64 | Años en las reglas de elegibilidad | Los «mínimos de años» de una vacante cuentan **solo tiempo de calendario**: la suma de puestos relacionados (D53) afecta al puntaje, no a la elegibilidad |

## 3. Cuándo aparece un candidato en los sugeridos de un reclutador

Se evalúa en este orden y la primera regla que lo oculta gana. **Ocultar no debe delatar:** ni totales, ni contadores, ni mensajes que dejen deducir que alguien fue filtrado.

| # | Regla | Efecto |
|---|---|---|
| 1 | El candidato apagó «descubrible» (BR-DATA-03) | No aparece; quien ya lo conoce puede escribirle (D8) |
| 2 | El candidato excluyó la cuenta del reclutador (D63) | No aparece; esa cuenta no puede escribirle |
| 3 | Su empleo actual, o la empresa cliente que declaró, es la empresa del reclutador (D3, D4) | No aparece, no puede postular ni escribir a esa empresa |
| 4 | Excluyó a la empresa del reclutador (D5) | No aparece; la empresa no puede escribirle |
| 5 | El reclutador lo excluyó (D6) | No aparece para ese reclutador |
| 6 | Otro reclutador de la empresa tiene un proceso activo con él (D11) | No aparece ni puede contactarse |
| 7 | Ya fue procesado para esa vacante (D12) | No aparece para esa vacante |
| 8 | Estado «Abierto a oportunidades» | Aparece detrás de «Buscando activamente» a puntaje similar (D20) |
| 9 | Estado «No disponible» | Aparece en un apartado aparte al final, marcado como tal (D7) |
| — | Resto | Aparece con identidad; con una nota de historial si la empresa ya lo procesó (D12) |

Las reglas 2 a 6 valen también para **escribirle**. La regla 3 se evalúa sobre todos los puestos del candidato (D49).

## 4. Reglas actuales que este alcance cambia

| Regla | Qué cambia |
|---|---|
| BR-VIS-03 | Un reclutador nunca ve el proceso de otro. Con D11 y D12 los reclutadores de **una misma empresa** comparten el estado y el historial de los procesos de la empresa (la empresa es la de ADR-0024). Además, las notas generales (D31) dejan ver a un reclutador lo que escribió sobre un candidato otro de **otra empresa** |
| BR-VIS-04, BR-MATCH-06 y la tarjeta enmascarada (REQ-C-07) | La vista del sugerido deja de ser anónima. La identidad **no** sale de `matching`, cuyas señales siguen sin datos personales por diseño (ADR-0017); hace falta una lectura propia en `cv` |
| BR-VIS-12 y BR-VIS-13 | La solicitud pasa a poder llevar texto y se envía sabiendo a quién. El contacto sigue revelándose solo al postular (D9) |
| BR-DATA-03 | «Descubrible» deja de significar «visible sin identidad». Con D8 es visible con nombre por omisión, lo que exige una elección clara al crear el perfil y reflejarlo en la política de privacidad (TD-052) |
| BR-CAND-04, BR-MATCH-07 y ADR-0030 | Hoy la disponibilidad solo desempata y nunca oculta a nadie. Con D7 **separa** a «No disponible» en un apartado final y mantiene la prioridad del resto. Requiere una enmienda de ADR-0030, que está aprobado |
| BR-CAND-05 y BR-CAND-06 | La exclusión actual solo oculta el estado «abierto a trabajar» y BR-CAND-06 dice que nunca restringe el perfil ni la postulación. D3 y D5 lo contradicen: hay que reescribirlas |
| BR-VIS-09 a BR-VIS-11 | Siguen para quien deja una empresa; falta aclarar cómo conviven con D12 |
| BR-TRACK-03 | El motivo de un descarte sigue oculto **al candidato**, pero con D12 lo ven los demás reclutadores de la empresa |
| BR-VIS-07 | La vacante oculta al candidato por la exclusión personal de su reclutador (D18) es un tercer mecanismo de ocultamiento, además de `hideIfNotEligible` y la exclusión por empresa; hay que distinguirlos |
| BR-ACCT-11 y ADR-0029 | La verificación deja de ser solo revisión de un operador (D21 a D23). Es una enmienda al ADR aprobado, que ya la dejaba como adición posterior; el aval entre colegas y la insignia de independiente son nuevos |
| PRD §4 | Dos no-objetivos dejan de serlo: detectar el empleador actual (D3, D4) y la exclusión por empresa (D5) |
| BR-VIS-11 y BR-VIS-12 | Hoy exigen que el candidato sea «descubrible» (y el primero, «abierto a trabajar»): con D7 y D8 se puede contactar a quien ya se conoce aunque no lo sea, y a un «No disponible» |

## 5. Datos que cambian (a decidir en el diseño)

- **Experiencias** (`cv`): hoy `company` es texto libre sin enlace. Hacen falta el enlace opcional a una empresa registrada, la empresa cliente opcional (D4, D14), la jornada y la relación de D50 (el término ya existe) y la acción atómica de cambio de puesto (D48, D49). Hoy los años son la unión de periodos (dos puestos simultáneos cuentan una vez): D53 cambia eso para los relacionados y es una enmienda del cálculo de experiencia (`tdd/matching-module.md` §15), con subida de `CODE_VERSION`.
- **Disponibilidad** (`cv`): pasa de `OPEN_TO_WORK`, `NOT_LOOKING` y `UNSET` a tres estados (D7), con migración de lo existente.
- **Listas de exclusión:** la del candidato por empresa (D5) y la del reclutador por candidato (D6).
- **Notas de perfil:** autor, empresa, alcance, texto, fecha y reportes (D30 a D38); las generales solo se añaden y pasan a «no actualizadas»; las internas se editan y borran.
- **Conversaciones y mensajes**, **candidatos guardados** y la **vista del historial por empresa** (D10 a D12).
- **Verificación** (`auth`): correo de verificación del dominio, avales (quién avala a quién, límite, revocación) y el tipo de insignia (empresa o independiente).
- **Vacante:** el interruptor del botón de mensaje directo (D15).
- **Alias de empresa:** los aprueba el operador (D4).

## 6. Riesgos que el responsable acepta y condiciones

1. **Visible con nombre por omisión (D8).** Hoy no hay usuarios reales, así que no hay migración ni aviso previo. Sí exige que al crear el perfil la persona **vea y elija** su estado, y que la política de privacidad lo diga (TD-052). Es lo que vuelve imprescindibles la detección del empleador (D3, D4) y la exclusión por empresa (D5): son la defensa de quien trabaja en una empresa con reclutadores en la plataforma.
2. **La detección puede fallar.** Si el candidato no declara su empleo actual o lo escribe de otra forma, su empresa podría verlo. La red de seguridad es su propia lista de exclusión; hay que decírselo al llenar el perfil.
3. **Ocultar y bloquear sin aviso al empleado actual (D3) y por el reclutador (D18)** contradice BR-CAND-06. Un perfil desactualizado (ya salió pero no puso la fecha de fin) deja de ver las vacantes de esa empresa sin saber por qué: la única pista es que las vacantes no aparecen, y el desbloqueo exige corregir la fecha. Quedan sin cubrir los traslados internos.
4. **Notas que el candidato no ve (D12, D30 a D35).** Una nota de alcance amplio es información sobre una persona, visible a reclutadores de otras empresas, que ella no puede ver, disputar ni corregir. Una nota falsa puede costarle ofertas sin que lo sepa; tras 90 días (D37) la nota se marca «no actualizada», aunque sigue visible, así que la mitigación es parcial. El responsable lo aceptó (D35). Mitigaciones que no cambian la decisión: solo quien procesó al candidato escribe (D32), el autor se identifica por empresa (D33), una nota desactualizada se supera con una nueva (D34) y a los 90 días se marca «no actualizada» (D37), cualquier reclutador puede reportar una nota para que un operador la retire, no modifica el perfil, y toda nota queda auditada. Hay que decirlo en la política de privacidad y es el punto principal para la revisión legal (TD-052); las notas no entran en la exportación (D24).
5. **Ni «No disponible» ni apagar «descubrible» detienen los mensajes (D7, D8).** Quien no quiera recibirlos depende de bloquear o excluir (D5, D63). La política de privacidad y la pantalla deben decirlo: hoy BR-DATA-03 se entiende como «dejar de ser visible». Cambia además ADR-0030, donde la disponibilidad es solo un desempate.

## 7. Lo que queda para el análisis

No quedan decisiones de producto abiertas. Lo que sigue es de diseño, y el ADR y el TDD detallado lo resuelven sin volver al responsable:

1. Modelo de datos, rutas y migraciones de `messaging`, de las notas, de los guardados y de la verificación.
2. Reglas `BR-MSG-*` y la reescritura de las reglas de §4.
3. Enmiendas a ADR-0029 y ADR-0030, y el ADR de `messaging`.
4. Texto exacto de los avisos y de la política de privacidad (TD-052).
5. Valores iniciales de las configuraciones (límites, plazos, N del aval).
6. Cómo se decide que dos puestos simultáneos son **el mismo rol** (D53, D54). Propuesta: la similitud entre los *embeddings* de las dos experiencias, que ya se calculan, con un umbral provisional versionado con la calibración; ante la duda se tratan como distintos y el desglose muestra cuál se sumó.
7. Cómo pesa en el puntaje el tiempo solapado de roles **distintos** (D54). Propuesta: como hoy, una vez, con la relevancia del que más se parece a la vacante.
8. Extensión del modelo de amenazas: acoso, enumeración de perfiles, suplantación de reclutadores, abuso de notas.

## 9. Análisis del 11-dic-2026: qué se resolvió

**Entregables:** ADR-0034 (módulo `messaging`), ADR-0035 (descubrimiento con identidad, empleador y exclusiones), ADR-0036 (notas de perfil), todos **aprobados con condiciones** el mismo día, la **enmienda 1** de ADR-0029 (verificación) y de ADR-0030 (tres estados), `business-rules.md` §10 (BR-MSG-01 a 16, BR-DISC-01 a 16, BR-NOTE-01 a 08 y la tabla de reglas vigentes que cambian), y las amenazas T-M1 a T-M6, T-D1, T-D2, T-N2, T-X1 y T-X2 en `threat-model-stride.md` §3.6. Se escribieron además el ADR-0025 (IA responsable) y el ADR-0037 (lectura del CV), que este paquete necesita y que estaban pendientes.

**Las ocho preguntas de §7**, con su respuesta:

| # de §7 | Respuesta | Dónde |
|---|---|---|
| 1 Modelo de datos, rutas y migraciones | Tablas por módulo y banderas; las rutas y migraciones concretas se escriben al construir cada paso, con el patrón de los demás módulos | ADR-0034 §2, ADR-0035 §3 a 8, ADR-0036 §3 |
| 2 Reglas `BR-*` y reescritura de §4 | Reglas nuevas escritas como **propuestas**; las vigentes se reescriben al construir (tabla en `business-rules.md` §10.4) | `business-rules.md` §10 |
| 3 Enmiendas | ADR-0029 y ADR-0030, enmienda 1 | ADR-0029, ADR-0030 |
| 4 Textos de avisos y de la política | Quedan para el paso que los muestra y para la revisión legal; el texto de los avisos de correo no lleva nunca el contenido | ADR-0034 §8, TD-052 |
| 5 Valores iniciales | Los de D27 (10 conversaciones, 30 contactos, 5 a «No disponible», independiente 10), aval **N = 5**, mensaje de 2 000 caracteres, congelación de 90 días, nota general de 500 caracteres y no actualizada a 90 días; todos en `jobseeker.*` | ADR-0034 §5, ADR-0029 enmienda 1, ADR-0036 |
| 6 Mismo rol | Similitud coseno de los *embeddings* de las experiencias con umbral provisional por modelo; ante la duda, distintos | ADR-0035 §9 |
| 7 Tiempo solapado de roles distintos | Cuenta una vez, con la relevancia del puesto que más se parece a la vacante | ADR-0035 §9 |
| 8 Modelo de amenazas | Extendido | `threat-model-stride.md` §3.6 |

**Decisiones de diseño nuevas** (el responsable no las pidió; son del análisis y se revisan al aprobar los ADR):

| # | Decisión |
|---|---|
| D65 | Una conversación por pareja de cuentas; si el candidato escribe desde una vacante y antes lo contactó el reclutador, es la misma |
| D66 | Un reclutador «acepta» el mensaje de un candidato **respondiéndolo**; no hay un botón aparte. Rechazarlo es no responder, y el candidato no ve ninguna diferencia |
| D67 | Los enlaces se muestran sin vista previa y con `nofollow noopener`; el texto se escapa siempre |
| D68 | Bloquear es silencioso: los mensajes siguientes se aceptan pero no se entregan |
| D69 | El sugerido con identidad **no lleva foto** ni contacto hasta que el candidato postule o conteste |
| D70 | Los filtros de visibilidad van **dentro** de la consulta de recuperación, no después del *top-K* |
| D71 | El empleador activo se evalúa **al consultar** (`end_date is null or end_date >= hoy`), sin trabajos programados |
| D72 | Los alias de empresa los aprueba un operador; un cambio de alias vuelve a enlazar las experiencias por el *outbox* |
| D73 | Las notas generales se marcan «no actualizadas» al calcular, no por un trabajo, y tienen dos banderas (`profile-notes`, `profile-notes-general`) |
| D74 | Quién «procesó o evaluó» a un candidato: una postulación a una vacante de **su empresa** o un proceso registrado en el pipeline; una invitación o un mensaje no bastan |
| D75 | La nota general **nunca** entra al puntaje, a los *embeddings* ni a la exportación del candidato |
| D76 | Banderas, todas `OFF`: `direct-messaging`, `talent-discovery-identity`, `profile-notes`, `profile-notes-general`, `recruiter-email-verification` y, para ADR-0037, `cv-reading` |
| D77 | Orden de construcción: verificación → descubrimiento → mensajería → contratado → experiencia → notas; la mensajería depende de la función de elegibilidad de contacto |
| D78 | Un aval o una verificación perdida no suspenden en cascada: mandan a **revisión** |

**Riesgos que se mantienen como condiciones de los ADR aprobados:** las notas que el candidato no ve (ADR-0036 §5) necesitan la revisión legal antes de encenderse, con un control en código; el cifrado de mensajes a nivel de aplicación queda como deuda (TD-091); y el bloque de descubrimiento sigue siendo el más riesgoso porque cambia código ya probado; la revisión encontró además que su filtrado exige cerrar TD-082 antes (ADR-0035 §2).

## 8. Alcance y estimación

Estimación inicial; **el análisis del 11-dic-2026 no la cambia** (9,5 sprints). La tabla sigue vigente.

| Bloque | Contenido | Sprints |
|---|---|---|
| Análisis | ADR de `messaging` y enmienda de ADR-0029 y ADR-0030, diseño detallado, reglas `BR-MSG-*`, reescritura de §4, amenazas | 1 |
| 0. Verificación del reclutador | Correo corporativo, aval de colegas con límite, insignia de independiente, respaldo (D21 a D23) | 1.5 |
| A. Descubrimiento con identidad | Estados (D7), detección del empleador (D3, D4), listas de exclusión (D5, D6), vista con identidad (D1, D8), procesos activos y terminados de la empresa (D11, D12), guardados (D10) | 3.5 |
| B. Mensajería | Conversaciones, botón en la vacante, mensaje de contacto, bandeja, avisos, bloquear y reportar, moderación, retención (D2, D15 a D29) | 2.5 |
| C. Contratado → experiencia | Propuesta de la experiencia y confirmación (D13) | 0.5 |
| D. Notas de perfil | Notas con alcance, autoría por empresa, historial por orden de fecha, estado «no actualizada» a los 90 días, notas internas editables, reporte y auditoría (D30 a D38) | 0.5 |
| **Total** | | **9.5** |

El bloque A toca código ya construido y probado (`matching`, `cv`, `ats`), por eso es el de mayor riesgo. Si el calendario aprieta, B y C pueden salir en una ola posterior sin deshacer A.
