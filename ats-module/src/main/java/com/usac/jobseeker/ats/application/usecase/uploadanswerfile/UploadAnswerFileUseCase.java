package com.usac.jobseeker.ats.application.usecase.uploadanswerfile;

/** Sube un archivo para responder una pregunta de archivo (BR-APPQ-01, ADR-0021 §2). */
public interface UploadAnswerFileUseCase {

  /**
   * @throws com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException sin ser candidato
   * @throws com.usac.jobseeker.common.domain.error.FileRejectedException tamaño, tipo, antivirus o
   *     tope de archivos sin usar
   * @throws com.usac.jobseeker.common.domain.error.UpstreamUnavailableException si el almacén o el
   *     antivirus no responden: nunca se guarda un archivo sin escanear
   */
  AnswerFileView execute(UploadAnswerFileCommand command);
}
