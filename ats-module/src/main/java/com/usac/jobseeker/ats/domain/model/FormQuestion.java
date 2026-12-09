package com.usac.jobseeker.ats.domain.model;

import java.util.List;
import java.util.Objects;

/**
 * Una pregunta del formulario de postulación tal como `job` la hace hoy (TDD de ats y tracker
 * §10.6). `ats` no guarda las preguntas: las pide al enviar y copia esta forma en cada respuesta
 * (BR-APPQ-13).
 *
 * @param field el campo del perfil vinculado, o nulo
 * @param prefilled lo que el perfil del candidato ya responde, normalizado; vacío si nada
 */
public record FormQuestion(
    int position,
    QuestionType type,
    String prompt,
    boolean required,
    List<String> options,
    String field,
    String fieldParameter,
    List<String> prefilled) {

  public FormQuestion {
    Objects.requireNonNull(type, "type");
    Objects.requireNonNull(prompt, "prompt");
    options = options == null ? List.of() : List.copyOf(options);
    prefilled = prefilled == null ? List.of() : List.copyOf(prefilled);
  }

  public boolean isPrefilled() {
    return !prefilled.isEmpty();
  }
}
