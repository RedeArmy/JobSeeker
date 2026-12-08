package com.usac.jobseeker.common.domain.rules;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * La clave con que se comparan nombres de habilidades escritos por personas: sin mayúsculas,
 * acentos ni puntuación, para que «Node.js», «node js» y «NODEJS» sean la misma. `+` y `#` se
 * conservan porque cambian el significado («C++» y «C#» no son «C»). Vive aquí porque la usan el
 * enlace a la taxonomía de `cv` y la comparación del puntaje de `matching`: si divergieran, un
 * enlace y una coincidencia podrían contradecirse (ADR-0019, `tdd/cv-module.md` §10.9).
 */
public final class SkillNames {

  private static final Pattern MARKS = Pattern.compile("\\p{M}+");
  private static final Pattern NOT_A_NAME_CHARACTER = Pattern.compile("[^a-z0-9+#]+");

  private SkillNames() {}

  /** La clave normalizada; vacía si el nombre es nulo o no tiene ningún carácter útil. */
  public static String key(String raw) {
    if (raw == null) {
      return "";
    }
    String lower = Normalizer.normalize(raw.toLowerCase(Locale.ROOT), Normalizer.Form.NFD);
    String plain = MARKS.matcher(lower).replaceAll("");
    return NOT_A_NAME_CHARACTER.matcher(plain).replaceAll("");
  }
}
