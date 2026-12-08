package com.usac.jobseeker.job.infrastructure.adapter.in.web;

import com.usac.jobseeker.job.application.support.ApplicationQuestionsView;
import com.usac.jobseeker.job.domain.model.ApplicationQuestion;
import com.usac.jobseeker.job.domain.model.ApplicationQuestionDraft;
import com.usac.jobseeker.job.domain.model.MappingSource;
import com.usac.jobseeker.job.domain.model.ProfileField;
import com.usac.jobseeker.job.domain.model.QuestionOrigin;
import com.usac.jobseeker.job.domain.model.QuestionType;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.UUID;

/**
 * El contrato de las preguntas de postulación en la API: una sola forma para enviarlas y recibirlas
 * (TDD de job §10.9). Con un campo vinculado el tipo se puede omitir, porque lo fija el campo.
 */
interface ApplicationQuestionsContract {

  @Schema(description = "Una pregunta de postulación (BR-APPQ-01 a 03 y 14).")
  record Question(
      @Schema(
              description =
                  "El tipo. Con `field` se puede omitir: lo fija el campo (BR-APPQ-14) y uno"
                      + " distinto se rechaza con `TYPE_NOT_FOR_FIELD`.")
          QuestionType type,
      @Schema(description = "El texto de la pregunta, hasta 500 caracteres.") String prompt,
      @Schema(
              description =
                  "Si es obligatoria (BR-APPQ-02). Su contenido nunca bloquea la postulación"
                      + " (BR-APPQ-08). Por defecto `false`.")
          Boolean required,
      @Schema(
              description =
                  "Solo en las de opción sin vínculo: de 2 a 10 opciones distintas, de hasta 100"
                      + " caracteres.")
          List<String> options,
      @Schema(
              description =
                  "El campo del perfil que la prellena (BR-APPQ-03). Sin él, la pregunta se"
                      + " responde desde cero.")
          ProfileField field,
      @Schema(
              description =
                  "Lo que el campo necesita: la habilidad en `SKILL`, el idioma ISO 639-1 en"
                      + " `LANGUAGE_PROFICIENCY` y el país ISO 3166-1 en `WORK_AUTHORIZATION`.",
              example = "en")
          String fieldParameter,
      @Schema(
              description =
                  "De dónde salió el vínculo: `MANUAL` por defecto, o `AI_SUGGESTED_ACCEPTED` si"
                      + " el reclutador aceptó una sugerencia (BR-APPQ-04).")
          MappingSource mappingSource,
      @Schema(
              description =
                  "De qué bolsa se copió (BR-APPQ-11): `STANDARD`. Sin valor, se escribió en la"
                      + " vacante. Se reenvía tal cual; la copia nunca cambia con la bolsa.")
          QuestionOrigin origin,
      @Schema(
              description =
                  "La pregunta de la bolsa de la que se copió; una que no existe es"
                      + " `400 UNKNOWN`.")
          UUID originId) {

    ApplicationQuestionDraft draft() {
      return new ApplicationQuestionDraft(
          type, prompt, required, options, field, fieldParameter, mappingSource, origin, originId);
    }

    static Question from(ApplicationQuestion q) {
      return new Question(
          q.type(),
          q.prompt(),
          q.required(),
          q.options().isEmpty() ? null : q.options(),
          q.field(),
          q.fieldParameter(),
          q.mappingSource(),
          q.origin(),
          q.originId());
    }
  }

  @Schema(description = "El formulario que debe quedar.")
  record Replace(
      @Schema(description = "Hasta 20, en el orden en que se preguntan.") List<Question> questions,
      @Schema(description = ApiDocs.VERSION_DESCRIPTION, example = "2") Long version) {

    List<ApplicationQuestionDraft> drafts() {
      if (questions == null) {
        return List.of();
      }
      // Una pregunta nula llega al dominio como nula, que la rechaza con su posición.
      return questions.stream().map(q -> q == null ? null : q.draft()).toList();
    }
  }

  @Schema(description = "Las preguntas de una vacante propia, con la versión de la vacante.")
  record Questions(
      @Schema(description = "Identificador de la vacante.") String jobPostingId,
      @Schema(description = "En el orden en que se preguntan.") List<Question> questions,
      @Schema(
              description =
                  "Si esta cuenta puede cambiarlas ahora (bandera `application-questions`)."
                      + " Sin ella, la vacante sigue preguntando lo que ya tiene.")
          boolean configurable,
      @Schema(description = "La versión a enviar al cambiarlas.", example = "3") long version) {

    static Questions from(ApplicationQuestionsView view) {
      return new Questions(
          view.posting().id().value().toString(),
          view.questions().stream().map(Question::from).toList(),
          view.configurable(),
          view.posting().version());
    }
  }
}
