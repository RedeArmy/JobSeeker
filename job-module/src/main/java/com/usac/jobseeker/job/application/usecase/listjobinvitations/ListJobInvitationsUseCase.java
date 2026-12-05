package com.usac.jobseeker.job.application.usecase.listjobinvitations;

import java.util.List;

/** Puerto de entrada: a quién invitó el dueño a postular pese a las reglas (BR-ELIG-09). */
public interface ListJobInvitationsUseCase {

  List<JobInvitation> execute(ListJobInvitationsQuery query);
}
