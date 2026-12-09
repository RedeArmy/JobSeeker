package com.usac.jobseeker.ats.application.usecase.submitapplication;

import com.usac.jobseeker.ats.domain.model.FormQuestion;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.List;
import java.util.UUID;

/**
 * El formulario de postulación que hace hoy `job`, con lo que el perfil ya responde (BR-APPQ-05).
 * Se pide al enviar, no se confía en lo que trae el cliente: la huella y el origen de cada
 * respuesta se deciden con esto (TDD de ats y tracker §10.6).
 */
public interface ApplicationFormPort {

  Form formFor(AccountId candidate, UUID jobPostingId);

  /**
   * @param fingerprint la huella actual del formulario (BR-APPQ-13)
   * @param questions vacía si la vacante se postula con un clic
   */
  record Form(String fingerprint, List<FormQuestion> questions) {

    public Form {
      questions = List.copyOf(questions);
    }
  }
}
