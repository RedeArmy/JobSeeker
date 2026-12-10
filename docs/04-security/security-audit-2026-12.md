# Auditoría de seguridad — diciembre de 2026

| Campo | Valor |
|---|---|
| **Estado** | 🟡 En revisión |
| **Versión** | 1.0 |
| **Fecha** | 9 de diciembre de 2026 |
| **Dueño del documento** | Responsable del proyecto |
| **Alcance** | Todo el repositorio en `main` (`f42a450`): 6 módulos de negocio, `common`, `app`, 59 plantillas, 53 migraciones, flujos de CI, compose y Dockerfile |
| **Documentos relacionados** | `threat-model-stride.md`, `security-architecture.md`, `docs/05-engineering/technical-debt-register.md`, `docs/05-engineering/senior-code-review-2026-12.md` |

## 1. Resumen

La postura de seguridad **del diseño y del código es sólida**: no se encontró ninguna vulnerabilidad explotable hoy en la aplicación tal como está construida (inyección, XSS, fallos de acceso, criptografía, subida de archivos). Los hallazgos están en lo que aún no existe: el despliegue (Supabase, proxy, contenedor), la cadena de suministro y la red de seguridad operativa (registros, límite de tasa, mamparos).

| Severidad | Hallazgos nuevos | Deuda registrada |
|---|---|---|
| S1 Crítica | 0 | — |
| S2 Alta | 1 | TD-066 |
| S3 Media | 6 de seguridad y privacidad | TD-067 ✅, TD-068 ✅, TD-069 ✅, TD-070 ✅, TD-071 ✅, TD-074 ✅ |
| S4 Baja | 1 | TD-079 ✅ |

✅ = pagado el 9 de diciembre de 2026 (TD-R72, TD-R73, TD-R74). El pago de TD-071 dejó dos pendientes nuevos: TD-083 (firma de imagen, sin registro) y TD-084 (reporte privado apagado en el repositorio; activado después por el responsable, TD-R83).

Los dos que más importan, porque son silenciosos si se despliega sin atenderlos: **TD-066** (sin RLS, la API de datos de Supabase podría exponer las tablas) y **TD-067** (métricas públicas en el puerto de la aplicación). Ambos son baratos de cerrar antes del primer despliegue y caros de descubrir después.

## 2. Método y límites

**Qué se hizo**

- Escaneo automático de todo el repositorio: Trivy (`fs` sobre `pom.xml`, Dockerfile y secretos, y `rootfs` sobre el JAR ejecutable de 66 MB): sin vulnerabilidades MEDIUM o superiores, sin secretos, sin errores de configuración.
- Búsqueda de patrones peligrosos en todo el código: SQL concatenado, `th:utext`, redirecciones con entrada, ejecución de procesos, deserialización, analizadores XML y ZIP, `csrf().disable()`, `permitAll`.
- Lectura completa de la configuración de seguridad (`SecurityConfiguration`) y de las piezas criptográficas y de entrada no confiable: filtro de webhook, verificador HMAC, cifrado del refresh token, fichas de baja, importación del ZIP de ESCO.
- Revisión de la autorización de los 123 endpoints que detectó el análisis de controladores (cada uno obtiene al actor; las 9 excepciones son públicas por diseño o lo leen del contexto).
- Revisión de la plantilla de las páginas (CSRF, estilos y scripts en línea, `hx-delete`), flujos de CI, compose, Dockerfile y configuración de perfiles.

**Qué no se hizo**

- No es una prueba de penetración: no hubo pruebas dinámicas (DAST), fuzzing ni intentos de explotación contra una instancia en marcha.
- No se leyeron línea por línea las 49 000 líneas de Java; los 123 endpoints se revisaron por su firma y los puntos de mayor riesgo, a fondo.
- No se verificó el comportamiento de un proyecto real de Supabase, de Clavaris en producción ni de un proxy inverso: no existen aún (ADR-0026). Lo que depende de ellos se marca como **Hipótesis**.
- No se revisó la seguridad de Clavaris, que tiene su propio repositorio.

## 3. Controles verificados

Esta tabla recoge lo que **funciona** y debe conservarse; cada fila se comprobó en el código, no en la documentación.

| Área | Control | Evidencia |
|---|---|---|
| Control de acceso | Tres cadenas separadas (webhook, API Bearer, web con sesión) y `denyAll` por defecto: una ruta nueva exige decidir su acceso | `SecurityConfiguration.java:109-300` |
| | La autoridad sale de la cuenta local en cada petición, nunca de los claims del token | `ActorFilter`, `JwtAuthenticationConverter` sin autoridades (línea 144) |
| | Validación de `aud`, emisor, vigencia, tipo de token y `sub` en la API | `ClavarisJwtDecoder` (validadores de la línea 135) |
| Sesión web | Cookie `__Host-SESSION`, `HttpOnly`, `Secure`, `SameSite=Lax`; tiempo de inactividad y absoluto; prueba de vida contra Clavaris con bloqueo por sesión | `DistributedSessionConfiguration`, `AbsoluteSessionTimeoutFilter` |
| | PKCE S256 explícito, no por defecto de la biblioteca | línea 213 |
| CSRF | Activo en la web (token en `<meta>` y `hx-headers`), desactivado solo en las cadenas sin cookie y en la baja de un clic, que se autoriza con una ficha firmada | `SecurityConfiguration`, plantillas |
| Cabeceras | CSP `default-src 'self'` sin `unsafe-inline`, HSTS un año con subdominios, `frame-ancestors 'none'`, `X-Frame-Options: DENY`, política de referencia y de permisos | `WebHeaders` (líneas 377-399); cero estilos o controladores en línea en las 59 plantillas |
| Inyección | Todo el SQL usa `JdbcClient` con parámetros con nombre; las concatenaciones que existen son de constantes (`OWNED`, `SELECT`) | revisión de todos los `.sql(` del repositorio |
| XSS | Cero `th:utext` ni `[(...)]` en las 59 plantillas | búsqueda en todo el árbol |
| Criptografía | Refresh token cifrado con AES-256-GCM, IV aleatorio de 12 bytes, AAD atada a la sesión, rotación por `kid` | `RefreshTokenCipher` |
| | Webhook: HMAC-SHA256 sobre el cuerpo crudo, comparación en tiempo constante (`MessageDigest.isEqual`), tolerancia de marca de tiempo, varios secretos para rotar y tope del cuerpo | `WebhookSignatureVerifier:94`, `ClavarisWebhookFilter:77` |
| | Ficha de baja firmada con HMAC y comparación en tiempo constante | `HmacUnsubscribeTokens:56` |
| Archivos | Tipo por contenido (nunca por extensión ni `Content-Type`), DOCX con macros rechazado, ClamAV antes de guardar y fallo cerrado, 5 MB, URL firmada de 5 minutos tras autorizar, clave de objeto nunca expuesta | ADR-0021, `FileIntake`, `FileContentRules` |
| Entrada no confiable | El ZIP de ESCO se lee por entradas con un tope de 100 MB cada una | `EscoZipTaxonomySource` (`MAX_ENTRY_BYTES`) |
| Disponibilidad | Límite de tasa por IP y por cuenta en Redis, con política propia para subidas; tiempo de espera obligatorio en todos los clientes HTTP, de correo y de Redis | `RateLimitConfiguration`, `*Properties` |
| Datos personales | Registros sin PII por convención (cero coincidencias en los mensajes revisados), exportación y borrado con cascada a Clavaris, redacción de PII antes de calcular embeddings | BR-DATA-01 a 06, `PiiRedactor` |
| Proceso | Secretos fuera del código (gitleaks en el CI), acciones fijadas por SHA con permisos mínimos, sin `pull_request_target`, compose con puertos solo en `127.0.0.1` y secretos obligatorios (`:?`), imagen sin privilegios | `.github/workflows`, `docker-compose.yml`, `Dockerfile` |
| Arquitectura | ArchUnit ARCH-01 a 14 bloquea el build; la regla «ARCH-11: `common` solo depende del JDK» impide una dependencia transversal de registro | `app/.../architecture` |

## 4. Hallazgos

Cada hallazgo tiene su ficha en el registro de deuda, con evidencia, interés, disparador y criterio de cierre. Aquí solo se resumen, con su categoría de OWASP Top 10 (2021).

| ID | Título | Sev | OWASP | Confianza |
|---|---|---|---|---|
| TD-066 | Sin RLS ni revocación de permisos: la API de datos de Supabase podría exponer las tablas | S2 | A05 Configuración | Hipótesis |
| TD-067 | `/actuator/prometheus` y `health` públicos en el puerto de la aplicación (**resuelto**, TD-R72) | S3 | A05 Configuración | Leída |
| TD-068 ✅ | El límite de tasa deja pasar todo si Redis cae, sin respaldo local | S3 | A04 Diseño, A07 Autenticación | Leída |
| TD-069 ✅ | Excepciones completas en los registros y sin red de seguridad contra PII | S3 | A09 Registro | Leída |
| TD-070 ✅ | Análisis estático sin seguridad ni concurrencia; mutación fuera del CI | S3 | A04, A06 | Medida |
| TD-071 | Sin SBOM, firma de imagen, `SECURITY` (política de reporte, en la raíz); `htmx` copiado a mano (**resuelto salvo la firma**, TD-R74, TD-083). *Corrección:* la huella de htmx ya la fijaba `VendoredAssetsTest`; faltaba vigilar versiones nuevas | S3 | A06, A08 Integridad | Medida |
| TD-074 ✅ | Sin mamparos ni cortacircuitos: una dependencia lenta agota hilos | S3 | A04 Diseño | Leída |
| TD-079 | Contenedor sin `read_only`, `cap_drop` ni `HEALTHCHECK` (**resuelto**, TD-R73) | S4 | A05 | Leída |

**Cobertura de OWASP Top 10 (2021)**

| Categoría | Estado |
|---|---|
| A01 Control de acceso roto | Verificado: `denyAll`, autoridad desde la base, 123 endpoints revisados |
| A02 Fallos criptográficos | Verificado: AES-GCM con AAD, HMAC en tiempo constante, HSTS |
| A03 Inyección | Verificado: SQL parametrizado, sin `th:utext` |
| A04 Diseño inseguro | Bueno (ADR, STRIDE); brechas TD-068 y TD-074 |
| A05 Configuración incorrecta | TD-066, TD-067, TD-079 (todos de despliegue) |
| A06 Componentes vulnerables | Verificado hoy con Trivy (0 hallazgos MEDIUM o superiores); falta la visibilidad continua (TD-070, TD-071) |
| A07 Fallos de autenticación | Delegada a Clavaris; TD-068 afecta al límite del inicio de sesión |
| A08 Integridad de software y datos | TD-071 |
| A09 Fallos de registro y monitoreo | TD-069; la observabilidad es buena (Prometheus, alertas, `traceId`) |
| A10 SSRF | Sin hallazgos: los clientes HTTP usan direcciones de configuración, nunca una URL que escriba la persona |

## 5. Riesgos que crecen con el sistema

Todavía no son fallos; son decisiones de hoy que dejan de ser válidas cuando algo cambie. Están registradas como deuda con su disparador.

- **Más de una instancia** (TD-072, TD-081): los trabajos programados asumen una sola; la bandeja serializa con un bloqueo global.
- **Más tráfico** (TD-073, TD-074): una transacción por petición para resolver al actor, hilos de plataforma y sin mamparos.
- **Corpus mayor** (TD-082): la recuperación vectorial filtra después del índice.
- **Datos que no se borran** (TD-080 ✅ pagado el 10-dic-2026 como TD-R86): `notification_deliveries` sin retención; ahora 90 días configurables, por confirmar en la política de privacidad.
- **Fin de soporte** (TD-049) y la dependencia retirada `RestTemplate` en la validación de tokens (TD-065): la subida de versión es el momento de revisar la seguridad de la cadena.

## 6. Plan de remediación

| Orden | Cuándo | Acciones |
|---|---|---|
| 1 | Antes del proyecto de Supabase | TD-066 (desactivar la API de datos, RLS sin políticas, revocar permisos, prueba en el CI) |
| 2 | Antes del primer despliegue | TD-067 (puerto de gestión), TD-079 (contenedor), TD-071 (SBOM, firma, `SECURITY` (política de reporte, en la raíz), `CODEOWNERS`) |
| 3 | Antes de usuarios reales | TD-068 (respaldo local del límite), TD-069 (conversor de registros), TD-074 (mamparos), TD-070 (SpotBugs y FindSecBugs, PIT, categorías de PMD) |
| 4 | Después de lo anterior | TD-072 (candados de trabajos) |

## 7. Pruebas que recomiendo y aún no existen

1. **DAST de línea base** (OWASP ZAP) contra el stack del compose en el CI, sobre `/app/**` con sesión y `/api/v1/**` con un token de pruebas.
2. **Fuzzing del analizador de DOCX y de imágenes** (`FileContentRules`, la reencodificación de fotos): son las únicas entradas binarias de personas desconocidas.
3. **Prueba de caos** con Toxiproxy: latencia de 25 s en ClamAV, Redis detenido y Clavaris lento, comprobando TD-068 y TD-074 y las decisiones de fallo abierto o cerrado de ADR-0011, ADR-0020 y ADR-0021.
4. **Revisión de la política de privacidad** con la retención real de cada tabla (TD-080), junto con TD-052.
5. **Prueba de penetración externa** acotada antes de abrir el piloto, con este documento como punto de partida.

## 8. Historial de cambios

| Versión | Fecha | Cambio |
|---|---|---|
| 1.0 | 2026-12-09 | Primera auditoría completa. Deuda TD-066 a TD-082 en el registro. |
