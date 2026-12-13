package com.usac.jobseeker.auth.application.usecase.getrecruitercompany;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * La empresa activa de un reclutador, con las claves de sus nombres y sus miembros: todo lo que
 * hace falta para medir reglas «contra la empresa» (ADR-0035 D5, D11, D14).
 */
public interface GetRecruiterCompanyUseCase {

  record RecruiterCompany(UUID companyId, Set<String> nameKeys, Set<AccountId> members) {}

  /** Vacío si no pertenece a ninguna: un independiente es su propia empresa (D61). */
  Optional<RecruiterCompany> execute(AccountId recruiter);
}
