package com.usac.jobseeker.common.application.features;

import java.util.Map;

/**
 * El catálogo de las banderas que el código pregunta (ADR-0033). Cada una nace por migración en
 * `OFF`, y una prueba exige que este catálogo y la tabla coincidan: una bandera que solo existe en
 * el código respondería siempre apagada sin que nadie lo notara.
 */
public final class FeatureFlags {

  /** Avisos de cambios de estado de una postulación (`tdd/notifications.md` §12). */
  public static final String APPLICATION_UPDATE_NOTICES = "application-update-notices";

  /** Configurar las preguntas de postulación de una vacante (`tdd/job-module.md` §10.9). */
  public static final String APPLICATION_QUESTIONS = "application-questions";

  /** Mover o descartar varias postulaciones de una vacante de una vez (REQ-R-05). */
  public static final String BULK_APPLICATION_ACTIONS = "bulk-application-actions";

  /** Guardar búsquedas de vacantes y recibir un aviso con las nuevas (REQ-C-02). */
  public static final String SAVED_SEARCH_ALERTS = "saved-search-alerts";

  /** Programar y ejecutar transiciones de estado de una vacante (BR-JOB-12 a 20). */
  public static final String SCHEDULED_TRANSITIONS = "scheduled-transitions";

  /** Mostrar el perfil del reclutador a quien consulta una de sus vacantes (BR-ACCT-08). */
  public static final String RECRUITER_PUBLIC_PROFILE = "recruiter-public-profile";

  /** Generar el CV propio en PDF y el CV de marca de un reclutador (BR-CVGEN-01 a 05). */
  public static final String CV_GENERATOR = "cv-generator";

  /** Verificar al reclutador por correo corporativo, aval o como independiente (ADR-0029). */
  public static final String RECRUITER_EMAIL_VERIFICATION = "recruiter-email-verification";

  /** Descubrir candidatos con nombre, empleador actual y exclusiones (ADR-0035). */
  public static final String TALENT_DISCOVERY_IDENTITY = "talent-discovery-identity";

  /** Cada bandera con la descripción que ve el operador. */
  public static final Map<String, String> CATALOG =
      Map.ofEntries(
          Map.entry(
              APPLICATION_UPDATE_NOTICES,
              "Avisos al candidato cuando cambia el estado de una de sus postulaciones"),
          Map.entry(
              APPLICATION_QUESTIONS, "Configurar las preguntas de postulación de una vacante"),
          Map.entry(
              BULK_APPLICATION_ACTIONS,
              "Mover o descartar varias postulaciones de una vacante de una vez"),
          Map.entry(
              SAVED_SEARCH_ALERTS,
              "Guardar búsquedas de vacantes y recibir un aviso con las nuevas"),
          Map.entry(
              SCHEDULED_TRANSITIONS, "Programar para una fecha el cambio de estado de una vacante"),
          Map.entry(
              RECRUITER_PUBLIC_PROFILE,
              "Mostrar el perfil del reclutador a quien consulta una de sus vacantes"),
          Map.entry(CV_GENERATOR, "Generar el CV propio en PDF y el CV de marca de un reclutador"),
          Map.entry(
              RECRUITER_EMAIL_VERIFICATION,
              "Verificar al reclutador por correo corporativo, aval de un colega o como independiente"),
          Map.entry(
              TALENT_DISCOVERY_IDENTITY,
              "Descubrir candidatos con nombre y perfil, con empleador actual y exclusiones"));

  private FeatureFlags() {}
}
