package com.usac.jobseeker.auth.application.support;

import com.usac.jobseeker.auth.domain.model.LegalDocument;
import java.util.List;

/**
 * Los documentos que toda cuenta debe haber aceptado, en su versión vigente (TD-052). Vacía
 * mientras no haya textos revisados publicados: entonces no se exige nada, y nunca se muestra un
 * borrador (`docs/06-operational/` está marcado 🔴).
 */
public record LegalPolicy(List<LegalDocument> required) {

  public LegalPolicy {
    required = List.copyOf(required);
  }

  public boolean enabled() {
    return !required.isEmpty();
  }
}
