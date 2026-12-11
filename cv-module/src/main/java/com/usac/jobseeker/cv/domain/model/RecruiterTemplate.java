package com.usac.jobseeker.cv.domain.model;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.Arrays;
import java.util.Objects;
import java.util.UUID;

/**
 * Una plantilla de marca de un reclutador (BR-CVGEN-01). Es inmutable: editar produce una versión
 * nueva. El logo, si lo hay, ya viene reducido y re-codificado; nunca es lo que subió la persona.
 *
 * @param logo vacío si no tiene; `logoType` es entonces `null` también
 */
public record RecruiterTemplate(
    UUID id,
    AccountId recruiterAccountId,
    TemplateBranding branding,
    byte[] logo,
    String logoType,
    long version,
    Instant createdAt,
    Instant updatedAt) {

  public static final long FIRST_VERSION = 1;
  public static final int MAX_PER_RECRUITER = 10;
  public static final int LOGO_MAX_BYTES = 300_000;

  public RecruiterTemplate {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(recruiterAccountId, "recruiterAccountId");
    Objects.requireNonNull(branding, "branding");
    Objects.requireNonNull(createdAt, "createdAt");
    Objects.requireNonNull(updatedAt, "updatedAt");
    if (version < FIRST_VERSION) {
      throw new IllegalArgumentException("la versión de una plantilla guardada empieza en 1");
    }
    if ((logo == null || logo.length == 0) != (logoType == null)) {
      throw new IllegalArgumentException("el logo y su tipo van juntos");
    }
    logo = logo == null ? new byte[0] : logo.clone();
  }

  public static RecruiterTemplate create(
      UUID id, AccountId owner, TemplateBranding branding, Instant now) {
    return new RecruiterTemplate(id, owner, branding, new byte[0], null, FIRST_VERSION, now, now);
  }

  public RecruiterTemplate edit(TemplateBranding newBranding, Instant now) {
    return new RecruiterTemplate(
        id, recruiterAccountId, newBranding, logo, logoType, version + 1, createdAt, now);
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
    if (!(other instanceof RecruiterTemplate that)) {
      return false;
    }
    return id.equals(that.id)
        && recruiterAccountId.equals(that.recruiterAccountId)
        && branding.equals(that.branding)
        && Arrays.equals(logo, that.logo)
        && Objects.equals(logoType, that.logoType)
        && version == that.version
        && createdAt.equals(that.createdAt)
        && updatedAt.equals(that.updatedAt);
  }

  @Override
  public int hashCode() {
    return Objects.hash(id, version, Arrays.hashCode(logo));
  }

  @Override
  public String toString() {
    // Ni el nombre ni los bytes del logo van a un log por accidente (BR-DATA-01).
    return "RecruiterTemplate[version=" + version + ", logo=" + hasLogo() + "]";
  }
}
