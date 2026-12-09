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

  /** Cada bandera con la descripción que ve el operador. */
  public static final Map<String, String> CATALOG =
      Map.of(
          APPLICATION_UPDATE_NOTICES,
          "Avisos al candidato cuando cambia el estado de una de sus postulaciones",
          APPLICATION_QUESTIONS,
          "Configurar las preguntas de postulación de una vacante");

  private FeatureFlags() {}
}
