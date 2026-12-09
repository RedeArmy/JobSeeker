package com.usac.jobseeker.job.domain.model;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Una pregunta de postulación ya validada, hija de la vacante (BR-APPQ-01). Se construye solo con
 * {@link ApplicationQuestions#of}, que valida el conjunto; este constructor solo comprueba lo que
 * no puede faltar nunca, para que una fila leída de la base no pase por las reglas de entrada.
 *
 * @param options las de la pregunta; vacía si no es de opción o si está vinculada, porque entonces
 *     las da el catálogo del campo (BR-APPQ-14)
 * @param field el campo vinculado, o nulo; con él, `mappingSource` no es nulo
 * @param origin la bolsa de la que se copió, o nulo; con ella, `originId` no es nulo
 */
public record ApplicationQuestion(
    QuestionType type,
    String prompt,
    boolean required,
    List<String> options,
    ProfileField field,
    String fieldParameter,
    MappingSource mappingSource,
    QuestionOrigin origin,
    UUID originId) {

  public ApplicationQuestion {
    Objects.requireNonNull(type, "type");
    Objects.requireNonNull(prompt, "prompt");
    options = options == null ? List.of() : List.copyOf(options);
    if ((field == null) != (mappingSource == null)) {
      throw new IllegalArgumentException("vínculo y origen van juntos");
    }
    if ((origin == null) != (originId == null)) {
      throw new IllegalArgumentException("la bolsa y su pregunta van juntas");
    }
  }

  /** Una pregunta escrita en la vacante, sin bolsa de origen. */
  public ApplicationQuestion(
      QuestionType type,
      String prompt,
      boolean required,
      List<String> options,
      ProfileField field,
      String fieldParameter,
      MappingSource mappingSource) {
    this(type, prompt, required, options, field, fieldParameter, mappingSource, null, null);
  }

  public boolean linked() {
    return field != null;
  }
}
