package com.usac.jobseeker.auth.domain.model;

import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * La clave con que se compara el nombre de una empresa (ADR-0035 D4): sin mayúsculas, acentos,
 * puntuación ni formas legales finales (S.A., Ltda.). La comparación es por igualdad exacta de la
 * clave, nunca parcial: «Banco» no es «Banco Industrial». Es la única definición de «mismo nombre»
 * del sistema, para que un empleo declarado y una empresa registrada coincidan igual en todas
 * partes.
 */
public final class CompanyNameKey {

  public static final int MAX_LENGTH = 120;
  private static final int MIN_KEY = 2;

  // Formas legales que solo se quitan al final del nombre, nunca en medio («Sociedad Minera»).
  private static final Set<String> LEGAL_WORDS =
      Set.of(
          "sa",
          "sas",
          "ltda",
          "limitada",
          "srl",
          "inc",
          "llc",
          "ltd",
          "corp",
          "corporation",
          "cia",
          "gmbh",
          "cv");
  private static final List<List<String>> LEGAL_PAIRS =
      List.of(
          List.of("s", "a"),
          List.of("s", "l"),
          List.of("s", "a", "s"),
          List.of("sociedad", "anonima"));

  private CompanyNameKey() {}

  /**
   * @throws ValidationFailedException si el nombre está vacío, es muy largo o queda sin contenido
   */
  public static String of(String name) {
    if (name == null || name.isBlank() || name.length() > MAX_LENGTH) {
      throw invalid();
    }
    List<String> tokens = new ArrayList<>(List.of(words(name).split(" ")));
    tokens.removeIf(String::isEmpty);
    List<String> trimmed = new ArrayList<>(tokens);
    stripLegalForms(trimmed);
    // Un nombre que es solo una forma legal («S.A.») se compara tal cual.
    String key = String.join(" ", trimmed.isEmpty() ? tokens : trimmed);
    if (key.length() < MIN_KEY) {
      throw invalid();
    }
    return key;
  }

  private static String words(String name) {
    StringBuilder out = new StringBuilder(name.length());
    for (char c : Normalizer.normalize(name, Normalizer.Form.NFD).toCharArray()) {
      if (Character.getType(c) == Character.NON_SPACING_MARK) {
        continue;
      }
      out.append(Character.isLetterOrDigit(c) ? Character.toLowerCase(c) : ' ');
    }
    return out.toString();
  }

  private static void stripLegalForms(List<String> tokens) {
    boolean changed = true;
    while (changed && tokens.size() > 1) {
      changed = false;
      for (List<String> pair : LEGAL_PAIRS) {
        if (endsWith(tokens, pair) && tokens.size() > pair.size()) {
          tokens.subList(tokens.size() - pair.size(), tokens.size()).clear();
          changed = true;
        }
      }
      String last = tokens.getLast();
      if (!changed && LEGAL_WORDS.contains(last)) {
        tokens.removeLast();
        changed = true;
      }
    }
  }

  private static boolean endsWith(List<String> tokens, List<String> suffix) {
    return tokens.size() >= suffix.size()
        && tokens.subList(tokens.size() - suffix.size(), tokens.size()).equals(suffix);
  }

  private static ValidationFailedException invalid() {
    return new ValidationFailedException(List.of(new FieldViolation("alias", "INVALID")));
  }
}
