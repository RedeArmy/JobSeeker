# Política de Privacidad
## Sistema Inteligente de Análisis de Compatibilidad CV-Vacante con CRM de Postulaciones ("JobSeeker")

| Campo | Valor |
|---|---|
| **Estado** | 🔴 Borrador técnico — **no publicar sin revisión legal profesional** |
| **Versión** | 1.1 — 14-dic-2026: se pone al día con lo construido; sigue sin revisión legal |
| **Fecha** | Agosto 2026 |
| **Documentos relacionados** | Business Rules (sección 8, BR-DATA-01 a 06), Security Architecture, ADR-0013, Terms of Service |

---

> ⚠️ **Este documento es un borrador técnico, no un documento legal listo para publicarse.** Se redactó a partir de las reglas de negocio y el mecanismo de datos ya documentados en este repositorio, para que el contenido sea consistente con lo que el sistema realmente hace — no a partir de una plantilla genérica. **No sustituye la revisión de un abogado** con conocimiento de la legislación aplicable (Guatemala y cualquier otra jurisdicción donde el producto opere), quien debe validar como mínimo: base legal para el tratamiento de datos, requisitos de consentimiento, transferencias internacionales de datos (Supabase, Ollama si corre en la nube, proveedores de OAuth social en Clavaris), y cualquier obligación sectorial aplicable a intermediación laboral. Ningún dato real de un usuario debe procesarse bajo esta política hasta que se apruebe.

## 1. Quiénes somos

[Completar: razón social o nombre del responsable del tratamiento, dirección, medio de contacto — pendiente de definir junto con `project-charter.md` §10, que todavía no tiene esta información resuelta].

JobSeeker es una plataforma que calcula compatibilidad entre perfiles profesionales (candidatos) y vacantes laborales (publicadas por reclutadores), con seguimiento de postulaciones. La autenticación e identidad de tu cuenta la gestiona un proveedor separado ("Clavaris") que actúa como encargado del tratamiento para este fin específico.

## 2. Qué datos recolectamos

| Categoría | Datos concretos | De dónde vienen |
|---|---|---|
| Identidad y acceso | Email, contraseña (nunca almacenada en texto plano — hash Argon2id), identidades sociales vinculadas (Google/GitHub si las usas) | Los proporcionas al registrarte, gestionados por Clavaris |
| Contacto para avisos | La dirección de correo de tu cuenta (una copia de la que tiene Clavaris, que se actualiza al iniciar sesión o cambiarla), si Clavaris la tiene verificada, tus preferencias de aviso y qué avisos se te enviaron por correo, sin su contenido | Clavaris nos la comunica al iniciar sesión o al confirmar un cambio |
| Perfil profesional | Nombre, titular profesional, biografía, foto, experiencia laboral, formación académica, certificaciones, proyectos | Los cargas directamente o los extraemos del CV que subes |
| Datos de postulación (candidatos) | CV cargado, habilidades, país de residencia, autorización de trabajo, modalidad e idioma preferidos, disposición a reubicarte, expectativa salarial, respuestas a preguntas de postulación | Los declaras en tu perfil o al postular a una vacante específica |
| Datos de reclutador | Empresa/agencia que representas, áreas de especialización, vacantes publicadas | Los proporcionas al usar la capacidad de reclutador |
| Verificación de reclutador | Si estás verificado, por qué vía, quién te avaló o verificó y, si usas correo corporativo, esa dirección solo hasta enviarte el enlace | La pides tú o la decide un operador |
| Exclusiones y preferencias de visibilidad | Empresas (el nombre que escribes) y cuentas que excluyes; candidatos que un reclutador excluye o guarda | Los declaras en la plataforma |
| Notas y decisiones de un proceso | Etapas, cambios de estado, motivo de descarte y notas internas que escribe el reclutador sobre una postulación | Los generan los reclutadores que te evalúan |
| Uso del producto | Qué días hiciste alguna acción y de qué tipo (por ejemplo «CV» o «postulación»), sin el contenido; y, si la contestas, tu encuesta de usabilidad y recomendación, sin tu nombre ni texto libre | Se generan al usar la plataforma o al contestar la encuesta, que es voluntaria |
| Registro de actividad sensible | Quién cambió el estado de una vacante o una postulación, vio los datos de un candidato, invitó, o pidió eliminar su cuenta; solo identificadores | Generados automáticamente |
| Datos técnicos | Dirección IP, identificador de sesión, registros de acceso (sin contenido de tu CV ni contraseña — BR-DATA-01) | Generados automáticamente al usar la plataforma |

## 3. Para qué usamos tus datos

- Calcular tu score de compatibilidad con vacantes (o de un candidato contigo, si eres reclutador) y mostrarte su desglose explicado.
- Permitirte postular, dar seguimiento a tus postulaciones, y a los reclutadores gestionar su proceso de selección.
- Sugerirte proactivamente a reclutadores compatibles, si tu perfil está marcado como descubrible (lo controlas tú, y puedes desactivarlo en cualquier momento).
- Generar tu CV en PDF, o el CV de marca que un reclutador arma a partir de tus datos para reenviarte a un cliente.
- Medir si el producto es útil y fácil de usar (adopción, usabilidad y recomendación), en cifras agregadas, también para el trabajo de tesis que lo origina.
- Responder por quién accedió a tus datos y qué hizo con ellos.
- Seguridad de la cuenta: detectar accesos indebidos, aplicar límites de uso razonables (rate limiting), prevenir fraude.
- Nunca usamos tus datos para entrenar modelos de terceros ni los vendemos.

El score de compatibilidad lo calcula un sistema automático, con modelos que corren en nuestra infraestructura; antes de procesar el texto de tu perfil quitamos los datos de contacto. Es una estimación orientativa y todavía **preliminar** (sin calibrar), y no decide por sí solo: las decisiones de un proceso las toman personas.

## 4. Con quién compartimos tus datos

- **Reclutadores**: cuando postulas a su vacante, o si tu perfil es descubrible y eres sugerido como compatible (ver 4.1). Además, los reclutadores de una misma empresa comparten lo que la empresa sabe de tus procesos, y si quien lleva una vacante deja la empresa, ella y sus postulaciones pasan a su respaldo o a quien asigne un operador. Quien ya no las gestiona conserva solo tu nombre y titular actuales, para poder invitarte.
- **Otros usuarios**, si eres reclutador: quien consulta una de tus vacantes publicadas puede ver tu nombre, foto, titular, biografía, empresa, especialización, experiencia y formación.
- **Clavaris** (proveedor de identidad), como encargado del tratamiento exclusivamente para gestionar tu autenticación.
- **Resend** (envío de correo transaccional), como encargado del tratamiento exclusivamente para entregarte los avisos de la plataforma, que pueden implicar transferir tu dirección de correo y el texto del aviso a su infraestructura. No enviamos publicidad.
- **Proveedores de infraestructura**: Supabase (base de datos en producción), y el proveedor de cómputo donde corra Ollama, si aplica — ambos como encargados del tratamiento, nunca como terceros con acceso independiente a tus datos.
- No vendemos ni cedemos tus datos a terceros con fines publicitarios.

### 4.1 Si apareces en las sugerencias (borrador, pendiente de revisión legal)

Cuando el descubrimiento con identidad está activo y tu perfil es descubrible, un reclutador verificado puede ver **tu nombre, tu perfil profesional y tu compatibilidad** con su vacante aunque no hayas postulado. No ve tu foto, tu correo, tu teléfono ni tus enlaces hasta que postules o respondas.

- Puede **guardarte en su lista personal**. No se te avisa y la lista no se comparte con sus colegas; se borra si eliminas tu cuenta. Tu descarga de datos no dice quién te guardó.
- Los reclutadores de **una misma empresa** comparten el historial de las postulaciones que hiciste a sus vacantes, con el motivo de un descarte y sus notas internas, que tú no ves. No ven el de otras empresas. Cada consulta queda registrada.
- Si te **contratan** por la plataforma, te proponemos añadir ese empleo a tu perfil; no entra hasta que lo confirmes.
- Puedes dejar de aparecer, **excluir empresas** concretas y ocultar tu perfil a cuentas concretas. No ves ni puedes postular a las vacantes de la empresa donde declaras trabajar, y ella no te ve.

## 5. Cuánto tiempo conservamos tus datos

Mientras tu cuenta esté activa, con una excepción: el registro de qué perfiles de candidato mostró la plataforma a cada reclutador (solo identificadores, sin tus datos de contacto) se conserva **90 días** y después se borra. Sirve para limitar cuántos perfiles puede ver un reclutador y para investigar un uso abusivo.

El registro de actividad sensible se conserva **24 meses**. Tus respuestas de encuesta pierden el vínculo contigo si eliminas tu cuenta; los días y tipos de actividad se conservan sin datos que te identifiquen.

Si solicitas la eliminación de tu cuenta:

1. Entra en un periodo de gracia de 30 días (configurable), durante el cual puedes cancelar la solicitud volviendo a iniciar sesión.
2. Vencido ese plazo, anonimizamos tu información personal identificable (nombre, contacto, CV, foto, y en tu perfil de candidato también tus habilidades, idiomas, autorizaciones de trabajo, expectativa salarial y disponibilidad) — no la borramos de forma que rompa el historial de procesos de selección en los que ya participaste, porque el reclutador que evaluó tu postulación tiene derecho a conservar su propio historial de decisión. La copia de tu correo que guardamos para los avisos y tus preferencias de aviso se borran en ese momento. Tu identidad de acceso (email, contraseña, cuentas sociales vinculadas) se elimina por completo del proveedor de identidad.

Ver sección 8 (tus derechos) para solicitar esto.

## 6. Tus derechos

- **Acceso**: puedes ver toda la información de tu perfil directamente en la plataforma.
- **Rectificación**: puedes editar tu perfil en cualquier momento.
- **Portabilidad**: puedes descargar en cualquier momento un archivo con tus datos (en formato JSON) y los CV y la foto que subiste. No incluye datos de otras personas ni las notas internas de quienes te evaluaron.
- **Eliminación**: puedes solicitar la eliminación de tu cuenta (sección 5).
- **Oposición al descubrimiento**: puedes desactivar la visibilidad de tu perfil ante sugerencias de reclutadores en cualquier momento, sin afectar tu capacidad de postular ni la visibilidad de tus postulaciones ya hechas.
- [Completar con el mecanismo de contacto real para ejercer estos derechos, y con cualquier derecho adicional que exija la legislación aplicable].

## 7. Seguridad

Cifrado en tránsito (TLS), contraseñas con Argon2id, autenticación con tokens de vida corta y rotación, límites de tasa contra abuso, y separación estricta de qué reclutador puede ver los datos de qué candidato. Detalle técnico completo en `security-architecture.md` (documento interno, no público).

## 8. Cambios a esta política

[Completar: mecanismo de notificación de cambios — pendiente de definir].

## 9. Contacto

[Completar: canal de contacto para preguntas de privacidad o ejercicio de derechos].
