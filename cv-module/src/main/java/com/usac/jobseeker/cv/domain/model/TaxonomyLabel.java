package com.usac.jobseeker.cv.domain.model;

import com.usac.jobseeker.common.domain.rules.SkillNames;
import java.util.Objects;

/**
 * Una etiqueta de la taxonomía en un idioma, con su clave normalizada (la de `SkillNames`).
 *
 * @param language código ISO 639-1 en minúsculas
 * @param label el texto tal como viene de ESCO o de la semilla local
 * @param kind el tipo de etiqueta; solo los que {@link SkillLabelKind#links()} enlazan
 */
public record TaxonomyLabel(String language, String label, SkillLabelKind kind) {

  /** Una etiqueta más larga no es un nombre de habilidad que alguien escriba; no se importa. */
  public static final int LABEL_MAX = 200;

  public TaxonomyLabel {
    Objects.requireNonNull(language, "language");
    Objects.requireNonNull(label, "label");
    Objects.requireNonNull(kind, "kind");
    label = label.strip();
  }

  public String key() {
    return SkillNames.key(label);
  }

  /** Si vale la pena guardarla: no vacía, de largo razonable y con una clave útil. */
  public boolean usable() {
    return !label.isEmpty()
        && label.length() <= LABEL_MAX
        && !key().isEmpty()
        && language.matches("[a-z]{2}");
  }
}
