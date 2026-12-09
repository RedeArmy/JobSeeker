package com.usac.jobseeker.job.application.usecase.prefillapplicationform;

import java.util.List;

/**
 * El formulario de postulación. Los tipos y campos van como texto: quien lo usa es otro módulo y no
 * importa el dominio de `job`.
 *
 * @param fingerprint la huella que el envío debe repetir (BR-APPQ-13)
 * @param questions vacía si la vacante no tiene preguntas o su dueño no tiene la bandera
 *     `application-questions`: entonces se postula con un clic, como antes
 */
public record ApplicationForm(String fingerprint, List<AskedQuestion> questions) {

  public ApplicationForm {
    questions = List.copyOf(questions);
  }

  /**
   * Una pregunta tal como se le hace al candidato.
   *
   * @param options las propias o, si está vinculada, las del catálogo del campo (BR-APPQ-14)
   * @param prefilled el valor que da el perfil, normalizado; vacío si no lo tiene (BR-APPQ-07)
   */
  public record AskedQuestion(
      int position,
      String type,
      String prompt,
      boolean required,
      List<String> options,
      String field,
      String fieldParameter,
      List<String> prefilled) {

    public AskedQuestion {
      options = List.copyOf(options);
      prefilled = List.copyOf(prefilled);
    }
  }
}
