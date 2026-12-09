package com.usac.jobseeker.ats.application.usecase.uploadanswerfile;

import com.usac.jobseeker.common.domain.model.AccountId;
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
}
