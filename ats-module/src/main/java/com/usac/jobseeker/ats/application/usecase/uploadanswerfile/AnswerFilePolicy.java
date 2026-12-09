package com.usac.jobseeker.ats.application.usecase.uploadanswerfile;

/**
 * Los límites de la subida (ADR-0021 §4), configurables.
 *
 * @param maxPending archivos subidos y aún sin usar por cuenta: frena subir sin postular
 */
public record AnswerFilePolicy(long maxBytes, int maxPending) {

  public AnswerFilePolicy {
    if (maxBytes <= 0 || maxPending <= 0) {
      throw new IllegalArgumentException("Los límites de los archivos deben ser positivos");
    }
  }
}
