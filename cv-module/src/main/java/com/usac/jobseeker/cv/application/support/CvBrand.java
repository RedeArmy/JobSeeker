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

  @Override
  public boolean equals(Object other) {
    return other
            instanceof
            CvBrand(
                String name,
                String primary,
                String secondary,
                String line,
                byte[] image,
                String type)
        && java.util.Objects.equals(displayName, name)
        && primaryColor.equals(primary)
        && secondaryColor.equals(secondary)
        && java.util.Objects.equals(footer, line)
        && java.util.Arrays.equals(logo, image)
        && java.util.Objects.equals(logoMediaType, type);
  }

  @Override
  public int hashCode() {
    return java.util.Objects.hash(
        displayName, primaryColor, secondaryColor, footer, java.util.Arrays.hashCode(logo));
  }

  @Override
  public String toString() {
    // Ni el nombre ni los bytes del logo van a un log por accidente (BR-DATA-01).
    return "CvBrand[logo=" + hasLogo() + "]";
  }

  /** El mismo CV con la marca por omisión: sin logo y con los colores neutros del CV propio. */
  public static CvBrand plain() {
    return new CvBrand(null, "#1f2937", "#6b7280", null, new byte[0], null);
  }
}
