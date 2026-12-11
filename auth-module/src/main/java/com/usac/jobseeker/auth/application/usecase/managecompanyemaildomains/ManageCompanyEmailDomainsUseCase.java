package com.usac.jobseeker.auth.application.usecase.managecompanyemaildomains;

import java.util.List;

/** Gestiona los dominios cuyo correo verifica a un reclutador de una empresa (ADR-0024 enm. 1). */
public interface ManageCompanyEmailDomainsUseCase {

  /**
   * @return los dominios de la empresa tras el cambio
   * @throws com.usac.jobseeker.common.domain.error.NotFoundException si quien llama no es operador,
   *     la bandera está apagada, o la empresa o el dominio no existen
   * @throws com.usac.jobseeker.common.domain.error.ValidationFailedException si el dominio no vale
   *     o es genérico
   * @throws com.usac.jobseeker.common.domain.error.AlreadyExistsException si el dominio ya es de
   *     otra empresa
   */
  List<String> execute(ManageCompanyEmailDomainsCommand command);
}
