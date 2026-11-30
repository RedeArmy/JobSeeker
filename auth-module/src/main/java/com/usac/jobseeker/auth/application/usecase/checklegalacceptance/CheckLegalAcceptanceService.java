package com.usac.jobseeker.auth.application.usecase.checklegalacceptance;

import com.usac.jobseeker.auth.application.support.LegalAcceptanceStorePort;
import com.usac.jobseeker.auth.application.support.LegalPolicy;
import com.usac.jobseeker.auth.domain.model.LegalDocument;
import java.util.List;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Corre en cada petición de
 * una cuenta (lo llama el filtro de la cadena), así que sin documentos exigidos no consulta nada, y
 * con ellos es una sola lectura por clave primaria. Una versión nueva vuelve a pedir la aceptación,
 * porque la anterior no cubre lo que cambió.
 */
public class CheckLegalAcceptanceService implements CheckLegalAcceptanceUseCase {

  private final LegalAcceptanceStorePort acceptances;
  private final LegalPolicy policy;

  public CheckLegalAcceptanceService(LegalAcceptanceStorePort acceptances, LegalPolicy policy) {
    this.acceptances = Objects.requireNonNull(acceptances, "acceptances");
    this.policy = Objects.requireNonNull(policy, "policy");
  }

  @Override
  @Transactional(readOnly = true)
  public List<LegalDocument> execute(CheckLegalAcceptanceQuery query) {
    if (!policy.enabled() || acceptances.acceptedAll(query.account(), policy.required())) {
      return List.of();
    }
    return policy.required();
  }
}
