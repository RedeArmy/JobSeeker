package com.usac.jobseeker.ats.application.usecase;

import com.usac.jobseeker.ats.application.support.AnswerFileStorePort;
import com.usac.jobseeker.ats.domain.model.AnswerFile;
import com.usac.jobseeker.ats.domain.model.ApplicationId;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Archivos de respuesta en memoria. Imita lo que la base impone: un archivo se usa una sola vez y
 * solo su dueño puede usarlo (la sentencia de vincular es condicional).
 */
public final class InMemoryAnswerFiles implements AnswerFileStorePort {

  public final Map<UUID, AnswerFile> rows = new LinkedHashMap<>();

  /** Simula que otra respuesta usó los archivos entre comprobar y vincular. */
  public boolean loseTheRace;

  public AnswerFile put(AnswerFile file) {
    rows.put(file.id(), file);
    return file;
  }

  @Override
  public void insert(AnswerFile file) {
    rows.put(file.id(), file);
  }

  @Override
  public long countUnattached(AccountId owner) {
    return rows.values().stream()
        .filter(f -> f.owner().equals(owner) && !f.attached() && !f.erased())
        .count();
  }

  @Override
  public Optional<AnswerFile> findById(UUID id) {
    return Optional.ofNullable(rows.get(id));
  }

  @Override
  public List<AnswerFile> findAll(Collection<UUID> ids) {
    return ids.stream().map(rows::get).filter(java.util.Objects::nonNull).toList();
  }

  @Override
  public Set<UUID> usable(AccountId owner, Collection<UUID> ids) {
    Set<UUID> usable = new HashSet<>();
    for (UUID id : ids) {
      AnswerFile f = rows.get(id);
      if (f != null && f.owner().equals(owner) && !f.attached() && !f.erased()) {
        usable.add(id);
      }
    }
    return usable;
  }

  @Override
  public int attach(AccountId owner, Collection<UUID> ids, ApplicationId application, Instant at) {
    if (loseTheRace) {
      return 0;
    }
    int attached = 0;
    for (UUID id : new HashSet<>(ids)) {
      AnswerFile f = rows.get(id);
      if (f != null && f.owner().equals(owner) && !f.attached() && !f.erased()) {
        rows.put(
            id,
            new AnswerFile(
                f.id(),
                f.owner(),
                f.objectKey(),
                f.displayName(),
                f.type(),
                f.sizeBytes(),
                f.sha256(),
                f.uploadedAt(),
                application,
                false));
        attached++;
      }
    }
    return attached;
  }

  @Override
  public List<String> eraseOf(AccountId owner) {
    List<String> keys = new ArrayList<>();
    for (AnswerFile f : List.copyOf(rows.values())) {
      if (f.owner().equals(owner) && !f.erased()) {
        keys.add(f.objectKey());
        rows.put(
            f.id(),
            new AnswerFile(
                f.id(),
                f.owner(),
                f.objectKey(),
                "archivo",
                f.type(),
                f.sizeBytes(),
                f.sha256(),
                f.uploadedAt(),
                f.application(),
                true));
      }
    }
    return keys;
  }

  @Override
  public List<String> discardUnattachedBefore(Instant cutoff, int limit) {
    List<AnswerFile> old =
        rows.values().stream()
            .filter(f -> !f.attached() && f.uploadedAt().isBefore(cutoff))
            .limit(limit)
            .toList();
    old.forEach(f -> rows.remove(f.id()));
    return old.stream().map(AnswerFile::objectKey).toList();
  }

  @Override
  public Set<String> referenced(Collection<String> keys) {
    Set<String> wanted = new HashSet<>(keys);
    Set<String> used = new HashSet<>();
    rows.values().stream().map(AnswerFile::objectKey).filter(wanted::contains).forEach(used::add);
    return used;
  }
}
