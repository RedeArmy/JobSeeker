package com.usac.jobseeker.auth.application.usecase.requestcompanymembership;

/** Puerto de entrada: pedir pertenecer a una empresa. */
public interface RequestCompanyMembershipUseCase {

  void execute(RequestCompanyMembershipCommand command);
}
