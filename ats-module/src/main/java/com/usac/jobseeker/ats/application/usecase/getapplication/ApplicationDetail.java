package com.usac.jobseeker.ats.application.usecase.getapplication;

import com.usac.jobseeker.ats.application.support.ApplicantProfilesPort;
import com.usac.jobseeker.ats.application.support.ApplicantScoresPort;
import com.usac.jobseeker.ats.application.usecase.uploadanswerfile.AnswerFileView;
import com.usac.jobseeker.ats.domain.model.ApplicationAnswer;
import com.usac.jobseeker.ats.domain.model.FormQuestion;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Lo que el reclutador dueño de la vacante ve de una postulación (TDD §4.1): el candidato **con su
 * contacto**, que al postular deja de estar enmascarado (REQ-C-07), el puntaje con su desglose y el
 * de postular, y el historial completo con los motivos de descarte (REQ-R-03).
 *
 * @param candidate nulo solo si `cv` ya no tiene el perfil, lo que no debería ocurrir
 */
public record ApplicationDetail(
    UUID applicationId,
    UUID jobPostingId,
    ApplicantProfilesPort.Profile candidate,
    String status,
    String stage,
    String rejectionReason,
    long version,
    Instant appliedAt,
    Instant updatedAt,
    ApplicantScoresPort.Score score,
    List<Change> history,
    List<Answer> answers) {

  public ApplicationDetail {
    history = List.copyOf(history);
    answers = List.copyOf(answers);
  }

  /** Sin formulario: una postulación de un clic. */
  public ApplicationDetail(
      UUID applicationId,
      UUID jobPostingId,
      ApplicantProfilesPort.Profile candidate,
      String status,
      String stage,
      String rejectionReason,
      long version,
      Instant appliedAt,
      Instant updatedAt,
      ApplicantScoresPort.Score score,
      List<Change> history) {
    this(
        applicationId,
        jobPostingId,
        candidate,
        status,
        stage,
        rejectionReason,
        version,
        appliedAt,
        updatedAt,
        score,
        history,
        List.of());
  }

  /**
   * Una respuesta del formulario con la pregunta tal como se hizo y su origen (BR-APPQ-09).
   *
   * @param value vacío si quedó sin responder o el candidato fue anonimizado (BR-DATA-05)
   * @param source `CANDIDATE_PROVIDED` o `AUTO_FILLED_FROM_PROFILE`
   * @param file el archivo, si la pregunta es de archivo y todavía hay fila; nunca su clave
   */
  public record Answer(
      int position,
      String type,
      String prompt,
      List<String> options,
      String field,
      String fieldParameter,
      List<String> value,
      String source,
      AnswerFileView file) {

    public Answer {
      options = List.copyOf(options);
      value = List.copyOf(value);
    }

    /** Sin archivo: la respuesta no es de tipo archivo. */
    public Answer(
        int position,
        String type,
        String prompt,
        List<String> options,
        String field,
        String fieldParameter,
        List<String> value,
        String source) {
      this(position, type, prompt, options, field, fieldParameter, value, source, null);
    }

    public Answer withFile(AnswerFileView shown) {
      return new Answer(
          position, type, prompt, options, field, fieldParameter, value, source, shown);
    }

    public static Answer of(ApplicationAnswer answer) {
      FormQuestion q = answer.question();
      return new Answer(
          q.position(),
          q.type().name(),
          q.prompt(),
          q.options(),
          q.field(),
          q.fieldParameter(),
          answer.value(),
          answer.source().name());
    }
  }

  /** Un cambio con quién lo hizo y, si fue un descarte, su motivo. */
  public record Change(
      String fromStatus,
      String fromStage,
      String toStatus,
      String toStage,
      String by,
      String rejectionReason,
      Instant changedAt) {}
}
