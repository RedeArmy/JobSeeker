package com.usac.jobseeker.auth.application.usecase.listpendingmemberships;

import com.usac.jobseeker.auth.domain.model.CompanyMembership;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.List;

/** Puerto de entrada: las solicitudes pendientes, solo para un operador (404 para los demás). */
public interface ListPendingMembershipsUseCase {

  List<CompanyMembership> execute(AccountId operator);
}
