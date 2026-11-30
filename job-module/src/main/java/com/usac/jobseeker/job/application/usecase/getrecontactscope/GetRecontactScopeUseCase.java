package com.usac.jobseeker.job.application.usecase.getrecontactscope;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.List;
import java.util.UUID;

/**
 * Puerto de entrada interno, para `ats` (BR-VIS-09 y 10): de qué procesos anteriores puede un
 * reclutador volver a invitar, y a qué vacante nueva.
 */
public interface GetRecontactScopeUseCase {

  /** Las vacantes de empresa que gestionó y ya no gestiona. */
  List<UUID> formerPostings(AccountId recruiter);

  /** Si la vacante es de su empresa actual, la gestiona, está publicada y recibe. */
  boolean canInviteTo(AccountId recruiter, UUID jobPostingId);

  /** Las vacantes a las que puede invitar, con su título, en tipos propios (ARCH-04). */
  List<InvitablePosting> invitablePostings(AccountId recruiter);

  record InvitablePosting(UUID id, String title) {}
}
