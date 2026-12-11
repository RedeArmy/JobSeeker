package com.usac.jobseeker.cv.domain.model;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * El perfil de reclutador de una cuenta (BR-ACCT-07). Es inmutable: editar produce una versión
 * nueva. La primera versión guardada es 1; el 0 se reserva para «aún no existe».
 */
public record RecruiterProfile(
    UUID id, AccountId accountId, RecruiterDetails details, long version, Instant updatedAt) {

  public static final long FIRST_VERSION = 1;

  public RecruiterProfile {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(accountId, "accountId");
    Objects.requireNonNull(details, "details");
    Objects.requireNonNull(updatedAt, "updatedAt");
    if (version < FIRST_VERSION) {
      throw new IllegalArgumentException("la versión de un perfil guardado empieza en 1");
    }
  }

  public static RecruiterProfile create(
      UUID id, AccountId accountId, RecruiterDetails details, Instant now) {
    return new RecruiterProfile(id, accountId, details, FIRST_VERSION, now);
  }

  public RecruiterProfile edit(RecruiterDetails newDetails, Instant now) {
    return new RecruiterProfile(id, accountId, newDetails, version + 1, now);
  }
}
