package com.usac.jobseeker.cv.application.usecase.hidereportedprofile;

import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Los perfiles retirados en memoria; los que existen se declaran con su cuenta y su versión. */
public final class InMemoryProfileModeration implements ProfileModerationStorePort {

  public final Map<UUID, Hidden> existing = new HashMap<>();
  public final Set<UUID> hidden = new HashSet<>();

  @Override
  public Optional<Hidden> hide(UUID candidateProfileId, Instant now) {
    if (!existing.containsKey(candidateProfileId) || !hidden.add(candidateProfileId)) {
      return Optional.empty();
    }
    return Optional.of(existing.get(candidateProfileId));
  }

  @Override
  public Optional<Hidden> restore(UUID candidateProfileId) {
    if (!hidden.remove(candidateProfileId)) {
      return Optional.empty();
    }
    return Optional.of(existing.get(candidateProfileId));
  }

  @Override
  public Set<UUID> hiddenAmong(Collection<UUID> candidateProfileIds) {
    Set<UUID> found = new HashSet<>(candidateProfileIds);
    found.retainAll(hidden);
    return found;
  }
}
