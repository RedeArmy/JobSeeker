package com.usac.jobseeker.cv.application.usecase.getrecruiterpresentation;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Lo que de un reclutador puede mostrarse a otros (BR-ACCT-08): sin datos de contacto, sin
 * certificaciones ni proyectos y sin nada del perfil de candidato (BR-ACCT-04). Quién puede verlo
 * lo decide `job`, que es quien sabe si tiene una vacante publicada; este valor solo reúne datos.
 *
 * @param publicId el identificador del perfil profesional: no es la cuenta, que nunca se expone
 * @param account solo para uso interno del llamador; nunca sale en una respuesta
 */
public record RecruiterPresentation(
    UUID publicId,
    AccountId account,
    String fullName,
    String headline,
    String bio,
    String company,
    List<String> specializations,
    List<Position> experiences,
    List<Study> education,
    boolean hasPhoto) {

  /** Una experiencia como se muestra; `end` nulo es «actual». */
  public record Position(
      String company, String title, LocalDate start, LocalDate end, String description) {}

  /** Una formación como se muestra. */
  public record Study(String institution, String degree, String level, LocalDate completion) {}

  public RecruiterPresentation {
    specializations = List.copyOf(specializations);
    experiences = List.copyOf(experiences);
    education = List.copyOf(education);
  }
}
