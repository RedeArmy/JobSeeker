package com.usac.jobseeker.cv.application.usecase.getcandidateidentities;

import java.time.LocalDate;
import java.util.List;

/**
 * Lo que un reclutador ve de un sugerido con identidad (ADR-0035, BR-DISC-01): nombre y perfil.
 * **Sin** correo, teléfono, foto ni enlaces. El texto libre viene como lo escribió la persona:
 * quien lo muestre debe quitarle los datos de contacto. Es un dato personal (BR-DATA-01).
 */
public record CandidateIdentity(
    String fullName, String headline, String bio, List<Position> positions, List<Study> studies) {

  public CandidateIdentity {
    positions = List.copyOf(positions);
    studies = List.copyOf(studies);
  }

  /** Un puesto, del más reciente al más antiguo; sin fecha de fin sigue activo. */
  public record Position(String title, String company, LocalDate startDate, LocalDate endDate) {}

  /** Una formación. */
  public record Study(String degree, String institution, LocalDate completionDate) {}
}
