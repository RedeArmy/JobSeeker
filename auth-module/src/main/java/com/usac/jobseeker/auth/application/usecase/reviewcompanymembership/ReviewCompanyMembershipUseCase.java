package com.usac.jobseeker.auth.application.usecase.reviewcompanymembership;

/** Puerto de entrada: la decisión de un operador sobre una pertenencia. */
public interface ReviewCompanyMembershipUseCase {

  void execute(ReviewCompanyMembershipCommand command);
}
