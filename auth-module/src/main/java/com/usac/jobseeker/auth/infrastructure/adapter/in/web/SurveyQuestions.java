package com.usac.jobseeker.auth.infrastructure.adapter.in.web;

import java.util.List;

/** Las diez afirmaciones de la SUS en español. Su orden importa: las pares son negativas. */
final class SurveyQuestions {

  static final List<String> SUS =
      List.of(
          "Creo que usaría este sistema con frecuencia.",
          "Encuentro el sistema innecesariamente complejo.",
          "Pienso que el sistema es fácil de usar.",
          "Creo que necesitaría ayuda de una persona técnica para usar este sistema.",
          "Las funciones del sistema están bien integradas.",
          "Pienso que hay demasiadas inconsistencias en el sistema.",
          "Imagino que la mayoría de las personas aprendería a usar el sistema muy rápido.",
          "Encuentro el sistema muy incómodo de usar.",
          "Me siento con confianza al usar el sistema.",
          "Necesité aprender muchas cosas antes de poder usar el sistema.");

  private SurveyQuestions() {}
}
