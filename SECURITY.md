# Política de seguridad

## Cómo reportar una vulnerabilidad

**No abras un issue público** con los detalles de una vulnerabilidad. Usa el reporte privado de
GitHub: pestaña *Security* del repositorio → *Report a vulnerability*. Si esa opción no aparece, abre un
issue que diga solo «quiero reportar una vulnerabilidad de forma privada», sin detalles, y la persona
responsable abrirá un canal privado contigo.

Incluye: qué encontraste, cómo reproducirlo, qué impacto crees que tiene y la versión o el commit.

## Qué esperar

- Acuse de recibo en un plazo de **5 días hábiles**.
- Evaluación inicial (severidad y si se confirma) en un plazo de **15 días hábiles**.
- Te mantenemos al tanto de la corrección y, si quieres, te reconocemos al publicarla.

Es un proyecto académico (tesis, USAC) mantenido por una persona: los plazos son un compromiso de
buena fe, no un contrato.

## Alcance

Dentro del alcance: el código de este repositorio, su imagen de contenedor y su configuración de
ejemplo. Fuera del alcance: el servicio de identidad Clavaris (tiene su propio repositorio), servicios
de terceros (Supabase, Resend) y las pruebas de denegación de servicio o de ingeniería social contra
personas reales.

## Versiones con corrección

Solo la rama `main`. El proyecto aún no tiene versiones publicadas para usuarios finales.

## Cómo está protegido el proyecto

El análisis de seguridad y sus pendientes están en `docs/04-security/security-audit-2026-12.md` y la
deuda en `docs/05-engineering/technical-debt-register.md`.
