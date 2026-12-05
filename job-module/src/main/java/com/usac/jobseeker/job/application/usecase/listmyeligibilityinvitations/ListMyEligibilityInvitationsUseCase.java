package com.usac.jobseeker.job.application.usecase.listmyeligibilityinvitations;

import java.util.List;

/**
 * Puerto de entrada: las vacantes publicadas a las que el candidato fue invitado pese a las reglas
 * (BR-ELIG-09, BR-VIS-08), para que las encuentre aunque una regla se las oculte del listado.
 */
public interface ListMyEligibilityInvitationsUseCase {

  List<MyEligibilityInvitation> execute(ListMyEligibilityInvitationsQuery query);
}
