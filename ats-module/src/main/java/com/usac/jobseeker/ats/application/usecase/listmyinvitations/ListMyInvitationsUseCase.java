package com.usac.jobseeker.ats.application.usecase.listmyinvitations;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.List;

/** Puerto de entrada interno, para `tracker`: las invitaciones pendientes del candidato. */
public interface ListMyInvitationsUseCase {

  List<Invitation> execute(AccountId candidate);
}
