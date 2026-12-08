package com.usac.jobseeker.cv.application.usecase.getskilltaxonomyversion;

import java.util.Objects;
import java.util.Optional;

/** Solo lee: la página es pública y no hay nada que autorizar ni contar. */
public class GetSkillTaxonomyVersionService implements GetSkillTaxonomyVersionUseCase {

  private final SkillTaxonomyVersionPort imports;

  public GetSkillTaxonomyVersionService(SkillTaxonomyVersionPort imports) {
    this.imports = Objects.requireNonNull(imports, "imports");
  }

  @Override
  public Optional<SkillTaxonomyVersion> execute() {
    return imports.lastImported();
  }
}
