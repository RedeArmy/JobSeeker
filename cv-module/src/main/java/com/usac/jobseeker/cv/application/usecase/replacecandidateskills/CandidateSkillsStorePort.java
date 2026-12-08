package com.usac.jobseeker.cv.application.usecase.replacecandidateskills;

import com.usac.jobseeker.cv.application.usecase.resolveskills.SkillLink;
import com.usac.jobseeker.cv.domain.model.CandidateProfileId;
import com.usac.jobseeker.cv.domain.model.CandidateSkill;
import java.util.List;
import java.util.Map;

/**
 * Puerto de salida de la escritura de habilidades. Reemplaza el conjunto **entero** del perfil
 * dado: lo anterior se borra y lo nuevo se escribe, dentro de la misma transacción del caso de uso.
 */
public interface CandidateSkillsStorePort {

  /**
   * @param links el enlace a la taxonomía por nombre de habilidad (ADR-0019); una habilidad sin
   *     entrada se guarda sin enlace
   */
  void replaceSkills(
      CandidateProfileId profileId, List<CandidateSkill> items, Map<String, SkillLink> links);

  /** Sin enlaces: para quien escribe habilidades sin pasar por la taxonomía (pruebas, semillas). */
  default void replaceSkills(CandidateProfileId profileId, List<CandidateSkill> items) {
    replaceSkills(profileId, items, Map.of());
  }
}
