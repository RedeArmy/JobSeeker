package com.usac.jobseeker.job.infrastructure.adapter.in.web;

import com.usac.jobseeker.job.application.usecase.managestandardquestions.StandardQuestionBank;
import com.usac.jobseeker.job.domain.model.ProfileField;
import com.usac.jobseeker.job.domain.model.QuestionCategory;
import com.usac.jobseeker.job.domain.model.QuestionType;
import com.usac.jobseeker.job.domain.model.StandardQuestion;
import com.usac.jobseeker.job.domain.model.StandardQuestionDraft;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.UUID;

/** El contrato de la bolsa de preguntas estándar en la API (BR-APPQ-10; TDD de job §10.9). */
interface StandardQuestionsContract {

  @Schema(
      name = "StandardQuestion",
      description =
          "Una pregunta de la bolsa estándar. Para usarla, el reclutador la copia a su vacante con"
              + " `origin: STANDARD` y este `id`; completa entonces si es obligatoria y lo que pida"
              + " el campo.")
  record Question(
      UUID id,
      @Schema(description = "Cómo se agrupa en la pantalla.") QuestionCategory category,
      @Schema(description = "El tipo; con `field`, el que fija el campo (BR-APPQ-14).")
          QuestionType type,
      String prompt,
      @Schema(description = "Solo en las de opción sin vínculo.") List<String> options,
      @Schema(description = "El campo del perfil que la prellena, sin su parámetro.")
          ProfileField field,
      @Schema(description = "Si se ofrece a los reclutadores; una retirada nunca se borra.")
          boolean active,
      @Schema(description = "`SEED` si viene de las migraciones, `OPERATOR` si la escribió uno.")
          StandardQuestion.Source source,
      @Schema(description = ApiDocs.VERSION_DESCRIPTION, example = "0") long version) {

    static Question from(StandardQuestion q) {
      var c = q.content();
      return new Question(
          q.id(),
          c.category(),
          c.type(),
          c.prompt(),
          c.options().isEmpty() ? null : c.options(),
          c.field(),
          q.active(),
          q.source(),
          q.version());
    }
  }

  @Schema(name = "StandardQuestionWrite", description = "Lo que escribe un operador.")
  record Write(
      QuestionCategory category,
      @Schema(description = "Con `field` se puede omitir: lo fija el campo.") QuestionType type,
      @Schema(description = "Hasta 500 caracteres.") String prompt,
      @Schema(description = "Solo en las de opción sin vínculo: de 2 a 10 distintas.")
          List<String> options,
      ProfileField field,
      @Schema(description = "Al editar, la versión que se vio.") Long version) {

    StandardQuestionDraft draft() {
      return new StandardQuestionDraft(category, type, prompt, options, field);
    }
  }

  @Schema(name = "StandardQuestionBank", description = "La bolsa completa, para operadores.")
  record Bank(
      List<Question> questions,
      @Schema(
              description =
                  "Si esta cuenta puede cambiarla ahora (bandera `application-questions`).")
          boolean configurable) {

    static Bank from(StandardQuestionBank bank) {
      return new Bank(bank.questions().stream().map(Question::from).toList(), bank.configurable());
    }
  }

  @Schema(name = "StandardQuestionVersion", description = "La versión que vio el operador.")
  record Version(Long version) {}
}
