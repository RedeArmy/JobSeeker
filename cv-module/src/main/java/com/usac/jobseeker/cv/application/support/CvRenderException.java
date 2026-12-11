package com.usac.jobseeker.cv.application.support;

/** El documento no se pudo generar; el mensaje nunca lleva datos del CV (BR-DATA-01). */
public final class CvRenderException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  public CvRenderException(String message, Throwable cause) {
    super(message, cause);
  }

  public CvRenderException(String message) {
    super(message);
  }
}
