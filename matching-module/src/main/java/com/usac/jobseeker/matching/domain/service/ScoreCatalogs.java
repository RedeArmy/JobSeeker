package com.usac.jobseeker.matching.domain.service;

import com.usac.jobseeker.common.domain.rules.SkillNames;
import java.util.List;

/**
 * Los catálogos cerrados que ordenan los niveles de formación e idioma, y la normalización de
 * nombres. Los valores son los de `cv` y `job`; aquí solo se les da un orden, que es lo que una
 * comparación necesita. Un valor que no está en el catálogo no tiene rango: no se compara.
 */
final class ScoreCatalogs {

  private static final List<String> EDUCATION =
      List.of(
          "SECONDARY", "TECHNICAL", "BACHELOR", "POSTGRAD_SPECIALIZATION", "MASTERS", "DOCTORATE");
  private static final List<String> PROFICIENCY =
      List.of("A1", "A2", "B1", "B2", "C1", "C2", "NATIVE");

  private ScoreCatalogs() {}

  // `List.of` lanza ante nulo en `indexOf`: un nivel sin declarar es un caso normal, no un error.
  /** Rango de 1 en adelante, o 0 si el valor es nulo o no está en el catálogo. */
  static int educationRank(String level) {
    return level == null ? 0 : EDUCATION.indexOf(level) + 1;
  }

  static int proficiencyRank(String proficiency) {
    return proficiency == null ? 0 : PROFICIENCY.indexOf(proficiency) + 1;
  }

  /**
   * La clave con que se comparan **habilidades**: el nombre normalizado y, si pertenece a un grupo
   * de alias, el del grupo («JS» y «JavaScript» son la misma). Los idiomas no la usan: son códigos
   * ISO validados en ambos lados.
   */
  static String skillKey(String raw) {
    return SkillAliases.canonical(nameKey(raw));
  }

  /**
   * La clave con que se comparan nombres escritos por personas. Es la de `common` porque el enlace
   * a la taxonomía de `cv` usa la misma (ADR-0019): las dos no pueden divergir.
   */
  static String nameKey(String raw) {
    return SkillNames.key(raw);
  }
}
