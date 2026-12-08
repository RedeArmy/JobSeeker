package com.usac.jobseeker.job.infrastructure.adapter.in.web;

import com.usac.jobseeker.job.application.usecase.listsavedquestions.SavedQuestionsView;
import com.usac.jobseeker.job.domain.model.SavedQuestion;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.UUID;

/** El contrato de las preguntas guardadas en la API (BR-APPQ-12; TDD de job §10.9). */
interface SavedQuestionsContract {

  @Schema(
      name = "SavedQuestion",
      description =
          "Una pregunta guardada. Para usarla se copia a la vacante con `origin: SAVED` y este"
              + " `id` (BR-APPQ-11).")
  record Saved(
      UUID id,
      @Schema(description = "La pregunta, sin origen.")
          ApplicationQuestionsContract.Question question,
      @Schema(description = ApiDocs.VERSION_DESCRIPTION, example = "0") long version) {

    static Saved from(SavedQuestion q) {
      return new Saved(
          q.id(), ApplicationQuestionsContract.Question.from(q.question()), q.version());
    }
  }

  @Schema(name = "SavedQuestionBank", description = "La bolsa que hoy ve la cuenta.")
  record Bank(
      List<Saved> questions,
      @Schema(description = "`true` si es la de su empresa activa; `false`, la personal.")
          boolean company,
      @Schema(
              description =
                  "Si esta cuenta puede cambiarla ahora (bandera `application-questions`).")
          boolean configurable,
      @Schema(description = "Si llegó al máximo y no admite más.") boolean full) {

    static Bank from(SavedQuestionsView view) {
      return new Bank(
          view.questions().stream().map(Saved::from).toList(),
          view.company(),
          view.configurable(),
          view.full());
    }
  }

  @Schema(name = "SavedQuestionWrite", description = "La pregunta que se guarda o corrige.")
  record Write(
      @Schema(description = "Su origen, si lo trae, se ignora.")
          ApplicationQuestionsContract.Question question,
      @Schema(description = "Al corregir, la versión que se vio.") Long version) {}
}
