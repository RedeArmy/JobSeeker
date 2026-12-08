package com.usac.jobseeker.ats.domain.model;

import java.util.List;

/**
 * Lo que el candidato manda para una pregunta del formulario.
 *
 * @param confirmed marcó «Confirmo» en una respuesta prellenada (BR-APPQ-06)
 */
public record GivenAnswer(List<String> value, boolean confirmed) {

  public GivenAnswer {
    value = value == null ? List.of() : List.copyOf(value);
  }
}
