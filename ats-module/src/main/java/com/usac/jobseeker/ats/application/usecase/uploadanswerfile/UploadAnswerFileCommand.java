package com.usac.jobseeker.ats.application.usecase.uploadanswerfile;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Arrays;
import java.util.Objects;

/**
 * @param originalName el nombre que trae el cliente; solo se sanea para mostrarlo, nunca llega a la
 *     clave del almacén ni a un registro (BR-DATA-01)
 */
public record UploadAnswerFileCommand(AccountId candidate, String originalName, byte[] content) {

  public UploadAnswerFileCommand {
    Objects.requireNonNull(candidate, "candidate");
    Objects.requireNonNull(content, "content");
  }

  // Un record compara los arreglos por referencia; aquí cuenta el contenido. `toString` no lo
  // imprime: es el archivo de una persona (BR-DATA-01).
  @Override
  public boolean equals(Object other) {
    return other instanceof UploadAnswerFileCommand that
        && candidate.equals(that.candidate)
        && Objects.equals(originalName, that.originalName)
        && Arrays.equals(content, that.content);
  }

  @Override
  public int hashCode() {
    return Objects.hash(candidate, originalName, Arrays.hashCode(content));
  }

  @Override
  public String toString() {
    return "UploadAnswerFileCommand[candidate=" + candidate + ", bytes=" + content.length + "]";
  }
}
