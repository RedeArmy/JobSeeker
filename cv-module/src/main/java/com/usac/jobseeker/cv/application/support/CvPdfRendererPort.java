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
}
