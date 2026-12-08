package com.usac.jobseeker.ats.application.usecase.listfollowups;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Una solicitud con sus preguntas y respuestas. Solo tipos simples: la consume `tracker` (ARCH-04).
 */
public record FollowUpView(
    UUID id, String status, Instant createdAt, Instant respondedAt, List<Item> items) {

  /** Una pregunta; `answer` vacía si no se respondió. */
  public record Item(
      int position,
      String prompt,
      String type,
      boolean required,
      List<String> options,
      List<String> answer) {}
}
