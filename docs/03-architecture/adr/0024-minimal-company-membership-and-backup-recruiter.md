# ADR-0024: Empresa mínima, pertenencia aprobada por un operador y reclutador de respaldo
## Sistema Inteligente de Análisis de Compatibilidad CV-Vacante con CRM de Postulaciones

| Campo | Valor |
|---|---|
| **Estado** | 🟡 En revisión — **propuesto**. Las cuatro decisiones de fondo las tomó el responsable el 29-nov-2026; falta que apruebe este texto |
| **Versión** | 1.0 |
| **Fecha** | 29-nov-2026 |
| **Documento relacionado** | ADR-0008, ADR-0013, ADR-0016, ADR-0029, BR-ACCT-12 a 17, BR-JOB-23 a 25, `tdd/company-backup.md` |

---

## Contexto

Cuando un reclutador cierra su cuenta o deja su empresa, sus procesos abiertos se quedaban sin nadie (TD-051) o seguían en manos de quien ya no pertenece a la empresa. El responsable pidió un **reclutador de respaldo** de la misma empresa que los reciba. Hasta hoy el sistema no modelaba empresas: todo era de cuentas individuales.

Traspasar una vacante es traspasar el acceso a los datos de sus candidatos, así que quién cuenta como «de la misma empresa» es una decisión de seguridad.

## Decisiones

1. **Empresa mínima:** una entidad con nombre, sin equipos, roles ni facturación. No reutiliza las organizaciones de Clavaris.
2. **La pertenencia la aprueba un operador de la plataforma**, como la verificación de reclutadores (ADR-0029). Un reclutador la pide con el nombre de su empresa; nadie se une solo.
3. **El respaldo es de la misma empresa y acepta la designación.**
4. **Salir de la empresa** lo declara el reclutador, o lo retira un operador.
5. **Sin respaldo, las vacantes publicadas se cierran** (como ya hacía BR-JOB-23); nunca se bloquea al titular.
6. **Al pedir la eliminación de la cuenta, el traspaso es inmediato y reversible:** si el titular cancela volviendo a entrar, las recupera.
7. **Vive en `auth`**, junto a la verificación de reclutadores y la lista de operadores: es quién es y a quién representa una cuenta. `job` ya depende de `auth`.

## Alternativas consideradas

| Alternativa | Por qué no |
|---|---|
| Empresa creada por el primer reclutador, que invita | Cualquiera podría crear una empresa con cualquier nombre e invitar a quien quisiera |
| Nombre de empresa declarado por cada reclutador | Bastaría escribir el nombre de otra empresa para recibir sus candidatos |
| Organizaciones de Clavaris | Mezcla identidad con negocio y exige ampliar el contrato con Clavaris |
| Traspasar al anonimizar (día 30) | Treinta días de candidatos sin nadie |

## Consecuencias

- Hay un trabajo manual nuevo para el operador (aprobar y retirar miembros).
- Las vacantes creadas **antes** de la aprobación son personales y no se traspasan.
- Los avisos son **dentro de la aplicación**: el correo espera a ADR-0022 y a un proveedor.
- **Los procesos son de la empresa** (decisión del responsable del 29-nov-2026): quien la deja pierde en el acto el acceso a sus vacantes y postulaciones, con o sin respaldo (BR-JOB-26). Sin respaldo quedan sin gestor hasta que haya cómo asignarlas (TD-055).
- **Las preguntas guardadas también son de la empresa** (decisión del responsable del 08-dic-2026, BR-APPQ-12): las comparten sus miembros activos, sin roles. Un reclutador sin empresa tiene una bolsa personal, que pasa a la empresa al unirse a ella. Por eso `auth` emite un evento nuevo al aprobar una pertenencia (`company.member_joined`). Diseño en `tdd/job-module.md` §10.9.
