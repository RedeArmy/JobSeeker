package com.usac.jobseeker.ats.application.support;

import com.usac.jobseeker.ats.domain.model.PipelineSubstage;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Puerto de salida de los estados internos del reclutador (REQ-R-01). Solo los lee y escribe quien
 * gestiona la vacante; el candidato no tiene ninguna ruta hacia aquí (BR-TRACK-03).
 */
public interface SubstageStorePort {

  /** Los estados de la vacante, por columna y orden. */
  List<PipelineSubstage> findByJob(UUID jobPostingId);

  Optional<PipelineSubstage> findById(UUID id);

  /** `false` si ya existe uno con ese nombre en la columna (sin distinguir mayúsculas). */
  boolean insert(PipelineSubstage substage);

  /** `false` si el nombre choca con otro de la columna o el estado ya no existe. */
  boolean rename(UUID id, String name);

  void setPositions(Map<UUID, Integer> positions);

  /** Borra el estado; sus postulaciones quedan en la columna, sin etiqueta. */
  void delete(UUID id);

  /** Asigna el estado a la postulación, o lo quita con `null`. */
  void assign(UUID applicationId, UUID substageId, Instant now);

  /** El estado de una postulación, si tiene. */
  Optional<UUID> substageOf(UUID applicationId);

  /** Los estados de varias postulaciones en una consulta (coding-standards §8.1). */
  default Map<UUID, UUID> substagesOf(Collection<UUID> applicationIds) {
    Map<UUID, UUID> found = new java.util.HashMap<>();
    for (UUID id : applicationIds) {
      substageOf(id).ifPresent(substage -> found.put(id, substage));
    }
    return found;
  }
}
