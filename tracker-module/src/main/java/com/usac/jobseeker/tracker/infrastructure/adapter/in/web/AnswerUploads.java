package com.usac.jobseeker.tracker.infrastructure.adapter.in.web;

import com.usac.jobseeker.ats.application.usecase.uploadanswerfile.UploadAnswerFileCommand;
import com.usac.jobseeker.ats.application.usecase.uploadanswerfile.UploadAnswerFileUseCase;
import com.usac.jobseeker.common.domain.error.FileRejectedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import org.springframework.util.MultiValueMap;
import org.springframework.web.multipart.MultipartFile;

/**
 * Los archivos de un formulario en pantalla (BR-APPQ-01, ADR-0021). Una página envía el archivo
 * junto con el resto del formulario (`multipart`), pero el flujo es el mismo que el de la API: se
 * sube cada uno por `ats` (tipo por contenido, antivirus, tope) y su `id` pasa a ser el valor de la
 * respuesta, así el envío posterior no distingue de dónde vino.
 */
final class AnswerUploads {

  private AnswerUploads() {}

  /**
   * Sube los archivos del formulario y pone su identificador como respuesta de la posición.
   *
   * @param filePrefix prefijo del campo de archivo, p. ej. `f` en `f2`
   * @param answerPrefix prefijo del campo de respuesta que lo recibe, p. ej. `a` en `a2`
   */
  static void apply(
      UploadAnswerFileUseCase upload,
      AccountId candidate,
      MultiValueMap<String, String> params,
      MultiValueMap<String, MultipartFile> files,
      String filePrefix,
      String answerPrefix) {
    if (files == null) {
      return;
    }
    files.forEach(
        (name, parts) -> {
          String position = positionOf(name, filePrefix);
          MultipartFile file = firstWithContent(parts);
          if (position != null && file != null) {
            var uploaded =
                upload.execute(
                    new UploadAnswerFileCommand(
                        candidate, file.getOriginalFilename(), bytes(file)));
            params.set(answerPrefix + position, uploaded.id().toString());
          }
        });
  }

  // ADR-0021 §7: sin almacén o sin antivirus no se acepta nada; se puede reintentar.
  static final String STORAGE_DOWN =
      "No pudimos guardar el archivo ahora. Inténtalo de nuevo en unos minutos.";

  /** El motivo del rechazo de un archivo, dicho a quien lo subió. */
  static String message(FileRejectedException rejected) {
    return switch (rejected.reason()) {
      case TOO_LARGE -> "El archivo es demasiado grande (máximo 5 MB).";
      case UNSUPPORTED_TYPE -> "El archivo no es válido: usa PDF, DOCX sin macros, PNG o JPEG.";
      case MALWARE_DETECTED -> "El archivo fue rechazado por seguridad.";
      case LIMIT_REACHED ->
          "Tienes demasiados archivos sin usar. Envía una respuesta o espera a que caduquen.";
    };
  }

  private static MultipartFile firstWithContent(List<MultipartFile> parts) {
    return parts.stream().filter(p -> !p.isEmpty()).findFirst().orElse(null);
  }

  private static String positionOf(String name, String prefix) {
    if (!name.startsWith(prefix) || name.length() == prefix.length()) {
      return null;
    }
    String rest = name.substring(prefix.length());
    return rest.chars().allMatch(Character::isDigit) ? rest : null;
  }

  private static byte[] bytes(MultipartFile file) {
    try {
      return file.getBytes();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
