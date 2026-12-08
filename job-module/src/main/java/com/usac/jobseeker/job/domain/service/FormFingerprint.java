package com.usac.jobseeker.job.domain.service;

import com.usac.jobseeker.job.domain.model.ApplicationQuestion;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;

/**
 * La huella del formulario de una vacante (BR-APPQ-13): un SHA-256 de lo que se le pregunta al
 * candidato, en orden. El envío la repite; si la vacante cambió sus preguntas entretanto, no
 * coincide y no se guarda nada. No incluye el origen ni los identificadores: guardar el mismo
 * conjunto otra vez no invalida un formulario abierto.
 */
public final class FormFingerprint {

  // Separadores que el validador nunca deja en un texto (son de control).
  private static final char FIELD = '\u001f';
  private static final char QUESTION = '\u001e';

  private FormFingerprint() {}

  public static String of(List<ApplicationQuestion> questions) {
    StringBuilder canonical = new StringBuilder();
    for (ApplicationQuestion q : questions) {
      canonical
          .append(q.type())
          .append(FIELD)
          .append(q.prompt())
          .append(FIELD)
          .append(q.required())
          .append(FIELD)
          .append(String.join(String.valueOf(FIELD), q.options()))
          .append(FIELD)
          .append(Objects.toString(q.field(), ""))
          .append(FIELD)
          .append(Objects.toString(q.fieldParameter(), ""))
          .append(QUESTION);
    }
    try {
      byte[] digest =
          MessageDigest.getInstance("SHA-256")
              .digest(canonical.toString().getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(digest);
    } catch (NoSuchAlgorithmException impossible) {
      // Toda JVM trae SHA-256 (especificación de MessageDigest).
      throw new IllegalStateException(impossible);
    }
  }
}
