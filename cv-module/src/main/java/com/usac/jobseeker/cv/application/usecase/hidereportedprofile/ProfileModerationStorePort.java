package com.usac.jobseeker.cv.application.usecase.hidereportedprofile;

import java.time.Instant;
import java.util.Collection;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Puerto de salida de los perfiles retirados por moderación (TD-087). Se agrega y se lee; la
 * persona no tiene ruta hacia aquí.
 */
public interface ProfileModerationStorePort {

  /** El perfil que quedó retirado ahora: su cuenta y su versión. */
  record Hidden(UUID accountId, long version) {}

  /**
   * Retira el perfil si existe y aún no lo estaba; vacío si no existe o ya estaba retirado, así
   * repetir la orden no repite nada.
   */
  Optional<Hidden> hide(UUID candidateProfileId, Instant now);

  /**
   * Devuelve el perfil a los sugeridos quitando su retiro (TD-089); vacío si no estaba retirado o
   * no existe, así repetir la orden no repite nada.
   */
  Optional<Hidden> restore(UUID candidateProfileId);

  /** De entre los perfiles pedidos, los retirados, en una consulta (coding-standards §8.1). */
  Set<UUID> hiddenAmong(Collection<UUID> candidateProfileIds);
}
