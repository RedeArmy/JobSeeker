package com.usac.jobseeker.auth.application.usecase.managecompanyaliases;

import com.usac.jobseeker.auth.application.support.CompanyAliasStorePort;
import java.util.List;

/** Gestiona los nombres con que se reconoce una empresa en los empleos declarados (ADR-0035 D4). */
public interface ManageCompanyAliasesUseCase {

  /**
   * @return los nombres de la empresa tras el cambio
   * @throws com.usac.jobseeker.common.domain.error.NotFoundException si quien llama no es operador,
   *     la bandera está apagada, o la empresa o el alias no existen
   * @throws com.usac.jobseeker.common.domain.error.ValidationFailedException si el alias no vale
   * @throws com.usac.jobseeker.common.domain.error.AlreadyExistsException si el nombre ya es de
   *     otra empresa
   */
  List<CompanyAliasStorePort.Alias> execute(ManageCompanyAliasesCommand command);
}
