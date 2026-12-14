# Guía para la revisión legal (TD-052)

| Campo | Valor |
|---|---|
| **Estado** | 🔴 Pendiente de revisión por un profesional del derecho |
| **Fecha** | 14-dic-2026 |
| **Para** | Quien revise `privacy-policy.md` y `terms-of-service.md` |

Los dos textos describen lo que el sistema hace hoy. Nadie con formación jurídica los ha revisado. Esta guía reúne lo que hay que decidir o confirmar; la columna «Respuesta» la llena quien revisa.

## 1. Preguntas

| # | Pregunta | Qué hace hoy el sistema | Respuesta |
|---|---|---|---|
| 1 | ¿Cuál es la base legal del tratamiento en Guatemala (y en otra jurisdicción donde se opere) y qué consentimiento exige? | Aceptación única de política y términos, registrada por versión | |
| 2 | ¿Se puede mostrar al candidato con nombre **por omisión** (opt-out) o debe ser opt-in? | Elige al crear el perfil; si no elige por la API, queda descubrible | |
| 3 | ¿Puede la empresa compartir entre sus reclutadores notas internas que el candidato no ve? ¿Tiene el candidato derecho a acceder a ellas? | La descarga de datos no las incluye | |
| 4 | ¿Son aceptables las notas generales que cruzan empresas y que el candidato no ve ni disputa (ADR-0036)? | **No construidas**; no deben construirse ni encenderse sin esta respuesta | |
| 5 | ¿Se puede ocultar un candidato a la empresa donde declara trabajar sin decírselo al reclutador? | Se hace con lo que la persona declara | |
| 6 | ¿Basta anonimizar (y no borrar) el historial de procesos al eliminar la cuenta? | 30 días de gracia y anonimización | |
| 7 | ¿Son correctos los plazos de conservación (90 días, 24 meses)? | Ver política §5 | |
| 8 | ¿Qué exige la transferencia internacional a Supabase, Resend y el proveedor de cómputo? | Regiones y proveedor de cómputo sin decidir (ADR-0026) | |
| 9 | ¿Hay edad mínima y cómo debe comprobarse? | Los términos piden capacidad legal; no se comprueba | |
| 10 | ¿Qué debe decirse sobre la evaluación automatizada y el derecho a revisión humana? | El score es orientativo, con desglose; decide el reclutador | |
| 11 | ¿Obligaciones propias de la intermediación laboral? | No analizadas | |
| 12 | Limitación de responsabilidad, ley aplicable y jurisdicción (términos §8 y §9) | Sin redactar | |
| 13 | ¿Cómo se avisan los cambios y por qué canal se ejercen los derechos? | Sin definir | |

## 2. Datos que debe completar el responsable del proyecto

Razón social o nombre del responsable del tratamiento, dirección, medio de contacto, proveedor de cómputo y regiones.

## 3. Después de la revisión

1. Aplicar las correcciones, completar los huecos y quitar los avisos de borrador.
2. Publicar ambos textos en una URL estable.
3. Configurar en cada entorno `LEGAL_TERMS_VERSION`, `LEGAL_TERMS_URL`, `LEGAL_PRIVACY_VERSION` y `LEGAL_PRIVACY_URL`: desde entonces la web y la API exigen aceptarlos (`tdd/account-lifecycle.md` §9).
4. Cerrar TD-052 y encender las banderas que dependen de ella (`talent-discovery-identity`, `recruiter-public-profile`) desde `/app/operator/feature-flags`, primero en `PILOT`.
