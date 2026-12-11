package com.usac.jobseeker.cv.application.support;

/**
 * La marca de un CV de reclutador: lo único que una plantilla de marca cambia (BR-CVGEN-01). Los
 * colores ya vienen validados como `#RRGGBB`; el logo, ya re-codificado (`null` si no tiene).
 */
public record CvBrand(
    String displayName,
    String primaryColor,
    String secondaryColor,
    String footer,
    byte[] logo,
    String logoMediaType) {

  public CvBrand {
    logo = logo == null ? new byte[0] : logo.clone();
  }

  @Override
  public byte[] logo() {
    return logo.clone();
  }

  public boolean hasLogo() {
    return logo.length > 0;
  }

  /** El mismo CV con la marca por omisión: sin logo y con los colores neutros del CV propio. */
  public static CvBrand plain() {
    return new CvBrand(null, "#1f2937", "#6b7280", null, new byte[0], null);
  }
}
