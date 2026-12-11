package com.usac.jobseeker.cv.application.support;

/**
 * Puerto de salida: convierte un CV a PDF. El adaptador es el único que conoce la plantilla y la
 * librería (ADR-0006); aquí solo viaja el contenido ya reducido a texto.
 */
public interface CvPdfRendererPort {

  /**
   * @param brand `CvBrand.plain()` para el CV propio
   * @throws CvRenderException si el documento no se pudo generar o excede el tamaño permitido
   */
  byte[] render(CvDocument document, CvBrand brand);

  /** El documento no se pudo generar; el mensaje nunca lleva datos del CV (BR-DATA-01). */
  final class CvRenderException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    public CvRenderException(String message, Throwable cause) {
      super(message, cause);
    }

    public CvRenderException(String message) {
      super(message);
    }
  }
}
