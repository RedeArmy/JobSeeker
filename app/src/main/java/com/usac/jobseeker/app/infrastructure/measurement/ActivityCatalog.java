package com.usac.jobseeker.app.infrastructure.measurement;

import com.usac.jobseeker.auth.domain.model.ActivityCategory;
import java.util.List;
import java.util.Optional;

/**
 * Qué categoría de actividad es cada ruta que cambia algo (tdd/product-measurement.md §3). Se
 * compara el **patrón** de la ruta, nunca la URL con sus identificadores. Una prueba recorre todas
 * las rutas mutantes y exige que estén aquí, con categoría o excluidas a propósito: una ruta nueva
 * no puede quedar sin decidir.
 */
final class ActivityCatalog {

  /** Prefijo de un patrón y su categoría; sin categoría, no cuenta. */
  private record Rule(String prefix, Optional<ActivityCategory> category) {}

  private static Rule counts(String prefix, ActivityCategory category) {
    return new Rule(prefix, Optional.of(category));
  }

  private static Rule ignored(String prefix) {
    return new Rule(prefix, Optional.empty());
  }

  // Gana la primera que coincide: lo más específico va antes.
  private static final List<Rule> RULES =
      List.of(
          // No son usar el producto, o las hace un operador o un sistema.
          ignored("/app/logout"),
          ignored("/app/notices"),
          ignored("/app/survey"),
          ignored("/app/legal"),
          ignored("/app/account/deletion"),
          ignored("/app/account/export"),
          ignored("/app/operator"),
          ignored("/api/v1/admin"),
          // REQ-P-05: denunciar no es usar el producto para buscar o contratar: no cuenta como
          // actividad.
          ignored("/api/v1/moderation"),
          ignored("/app/report"),
          // Ver el perfil público de un reclutador es leer; no genera actividad propia
          // (BR-ACCT-08).
          ignored("/app/recruiters"),
          ignored("/api/v1/webhooks"),
          ignored("/api/v1/me/deletion-request"),
          ignored("/api/v1/me/notices"),
          ignored("/api/v1/me/legal"),
          // BR-MATCH-11: valorar un puntaje es trabajo con candidatos o con la búsqueda propia.
          counts(
              "/api/v1/matching/jobs/{jobId}/suggestions/{candidateProfileId}/feedback",
              ActivityCategory.PIPELINE),
          counts("/api/v1/matching/jobs/{jobId}/score/feedback", ActivityCategory.APPLICATION),
          ignored("/api/v1/matching"),
          // Sin sesión: la hace quien abre el enlace del correo, no una cuenta que use el producto.
          ignored("/notificaciones"),
          // Acciones con efecto.
          counts("/app/candidate-cv", ActivityCategory.CV),
          counts("/api/v1/me/candidate-profile/cv", ActivityCategory.CV),
          // BR-VIS-12: pedir contacto a un sugerido es invitar (antes que las reglas generales).
          counts("/app/jobs/{id}/contact-requests", ActivityCategory.INVITATION),
          counts("/app/jobs/{id}/suggestions/{profileId}/feedback", ActivityCategory.PIPELINE),
          counts("/app/jobs/{id}/score/feedback", ActivityCategory.APPLICATION),
          counts("/api/v1/ats/jobs/{jobId}/contact-requests", ActivityCategory.INVITATION),
          counts("/app/jobs/{id}/application", ActivityCategory.APPLICATION),
          counts("/app/applications", ActivityCategory.APPLICATION),
          counts("/api/v1/tracker/invitations", ActivityCategory.INVITATION),
          counts("/api/v1/tracker", ActivityCategory.APPLICATION),
          // Postular y retirar son del candidato aunque vivan en `ats`.
          counts("/api/v1/ats/jobs/{id}/applications", ActivityCategory.APPLICATION),
          counts("/api/v1/ats/applications/{id}/withdrawal", ActivityCategory.APPLICATION),
          counts("/api/v1/ats/invitations", ActivityCategory.INVITATION),
          counts("/app/jobs", ActivityCategory.POSTING),
          counts("/api/v1/job", ActivityCategory.POSTING),
          counts("/app/pipeline", ActivityCategory.PIPELINE),
          // ADR-0035 D6: excluir a un candidato es trabajo del reclutador con candidatos.
          counts("/api/v1/me/candidate-exclusions", ActivityCategory.PIPELINE),
          counts("/api/v1/ats", ActivityCategory.PIPELINE),
          counts("/app/saved-candidates", ActivityCategory.PIPELINE),
          ignored("/app/company-history"),
          counts("/app/excluded-candidates", ActivityCategory.PIPELINE),
          counts("/app/invitations", ActivityCategory.INVITATION),
          counts("/app/recontact", ActivityCategory.INVITATION),
          counts("/app/company", ActivityCategory.COMPANY),
          counts("/api/v1/me/company", ActivityCategory.COMPANY),
          counts("/api/v1/me/backup", ActivityCategory.COMPANY),
          counts("/app/account/recruiter", ActivityCategory.ACCOUNT),
          counts("/app/account/notifications", ActivityCategory.ACCOUNT),
          counts("/api/v1/me/notification-preferences", ActivityCategory.ACCOUNT),
          counts("/api/v1/me/recruiter-capability", ActivityCategory.ACCOUNT),
          counts("/app/profile", ActivityCategory.PROFILE),
          counts("/app/experience-proposals", ActivityCategory.PROFILE),
          counts("/api/v1/me/experience-proposals", ActivityCategory.PROFILE),
          counts("/app/candidate-profile", ActivityCategory.PROFILE),
          counts("/app/candidate-visibility", ActivityCategory.PROFILE),
          counts("/app/recruiter-profile", ActivityCategory.PROFILE),
          counts("/app/recruiter-verification", ActivityCategory.ACCOUNT),
          counts("/api/v1/me/recruiter-verification", ActivityCategory.ACCOUNT),
          counts("/app/recruiter-templates", ActivityCategory.PROFILE),
          counts("/api/v1/me/recruiter-templates", ActivityCategory.PROFILE),
          counts("/api/v1/me/recruiter-profile", ActivityCategory.PROFILE),
          counts("/api/v1/me/professional-profile", ActivityCategory.PROFILE),
          counts("/api/v1/me/candidate-profile", ActivityCategory.PROFILE));

  private ActivityCatalog() {}

  /** Vacío si la ruta no está en el catálogo o está excluida. */
  static Optional<ActivityCategory> categoryOf(String pattern) {
    return rule(pattern).flatMap(Rule::category);
  }

  /** Si alguien decidió sobre esta ruta, contarla o no. */
  static boolean knows(String pattern) {
    return rule(pattern).isPresent();
  }

  private static Optional<Rule> rule(String pattern) {
    return RULES.stream().filter(r -> pattern.startsWith(r.prefix())).findFirst();
  }
}
