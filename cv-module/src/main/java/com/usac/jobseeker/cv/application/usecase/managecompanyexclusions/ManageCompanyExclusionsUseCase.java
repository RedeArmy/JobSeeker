package com.usac.jobseeker.cv.application.usecase.managecompanyexclusions;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.List;
import java.util.UUID;

/**
 * La lista de empresas excluidas del candidato (ADR-0035 D5): no ve sus vacantes, y desde el paso
 * de elegibilidad ellas tampoco lo ven ni le escriben. La empresa no se entera. Detrás de la
 * bandera `talent-discovery-identity`: apagada, el canal no existe (`404`).
 */
public interface ManageCompanyExclusionsUseCase {

  List<CompanyExclusion> list(AccountId candidate);

  List<CompanyExclusion> add(AccountId candidate, String companyName);

  List<CompanyExclusion> remove(AccountId candidate, UUID id);
}
