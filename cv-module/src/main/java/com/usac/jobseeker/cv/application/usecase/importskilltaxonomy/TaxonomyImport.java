package com.usac.jobseeker.cv.application.usecase.importskilltaxonomy;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** La fila de `skill_taxonomy_imports`: qué se importó, con qué hashes y cuánto (control D2). */
public record TaxonomyImport(
    UUID id,
    String version,
    List<TaxonomyFile> files,
    String localSeedSha256,
    int concepts,
    int labels,
    Instant importedAt) {

  public TaxonomyImport {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(version, "version");
    Objects.requireNonNull(localSeedSha256, "localSeedSha256");
    Objects.requireNonNull(importedAt, "importedAt");
    files = List.copyOf(files);
  }
}
