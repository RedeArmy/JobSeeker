package com.usac.jobseeker.ats.application.support;

import java.net.URI;
import java.util.UUID;

/**
 * La descarga de la versión del CV con que se postuló, firmada por `cv` (ADR-0021 §3). `ats`
 * autoriza antes de pedirla: `cv` no conoce las postulaciones (ARCH-06).
 */
public interface ApplicationCvPort {

  /** La URL firmada, o por qué no la hay. */
  sealed interface Download {}

  /** URL de vida corta: un secreto al portador, nunca se registra. */
  record Signed(URI url) implements Download {}

  /** El titular eliminó su cuenta y la versión se borró (BR-DATA-05). */
  record Gone() implements Download {}

  /** La versión no existe; con la clave foránea de `applications` no debería ocurrir. */
  record Missing() implements Download {}

  Download presign(UUID candidateProfileId, UUID cvFileId);
}
