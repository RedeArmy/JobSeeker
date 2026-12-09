package com.usac.jobseeker.ats.application.usecase.listfollowups;

import com.usac.jobseeker.ats.application.usecase.uploadanswerfile.AnswerFileView;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Una solicitud con sus preguntas y respuestas. Solo tipos simples: la consume `tracker` (ARCH-04).
 */
public record FollowUpView(
    UUID id, String status, Instant createdAt, Instant respondedAt, List<Item> items) {

  /** Una pregunta; `answer` vacía si no se respondió; `file` solo en las de archivo. */
  public record Item(
      int position,
      String prompt,
      String type,
      boolean required,
      List<String> options,
      List<String> answer,
      AnswerFileView file) {

    /** Sin archivo: la pregunta no es de archivo. */
    public Item(
        int position,
        String prompt,
        String type,
        boolean required,
        List<String> options,
        List<String> answer) {
      this(position, prompt, type, required, options, answer, null);
    }
  }
}
