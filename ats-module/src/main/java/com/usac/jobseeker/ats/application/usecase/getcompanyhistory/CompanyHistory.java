package com.usac.jobseeker.ats.application.usecase.getcompanyhistory;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Lo que la empresa ya hizo con un candidato (ADR-0035 §5, D12). Solo para sus reclutadores: el
 * candidato nunca ve el motivo del descarte ni las notas (BR-TRACK-03).
 */
public record CompanyHistory(String candidateName, List<Process> processes) {

  public CompanyHistory {
    processes = List.copyOf(processes);
  }

  /** Una postulación a una vacante de la empresa. */
  public record Process(
      UUID applicationId,
      String jobTitle,
      String handledBy,
      String status,
      String stage,
      String rejectionReason,
      Instant appliedAt,
      List<Change> changes,
      List<Note> notes) {}

  /** Un cambio de estado o de etapa. */
  public record Change(String status, String stage, Instant at) {}

  /** Una nota interna y quién la escribió. */
  public record Note(String author, String body, Instant at) {}
}
