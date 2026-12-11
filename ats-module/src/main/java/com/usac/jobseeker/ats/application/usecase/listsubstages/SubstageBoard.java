package com.usac.jobseeker.ats.application.usecase.listsubstages;

import com.usac.jobseeker.ats.domain.model.PipelineSubstage;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Los estados internos de una vacante y cuál tiene cada postulación. Solo para quien gestiona la
 * vacante: el candidato nunca lo ve (BR-TRACK-03).
 *
 * @param assignments identificador de la postulación → identificador de su estado interno; las
 *     postulaciones sin etiqueta no aparecen
 */
public record SubstageBoard(List<PipelineSubstage> substages, Map<UUID, UUID> assignments) {

  public SubstageBoard {
    substages = List.copyOf(substages);
    assignments = Map.copyOf(assignments);
  }
}
