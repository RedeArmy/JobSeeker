package com.usac.jobseeker.ats.application.support;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.List;
import java.util.UUID;

/** Lo que `job` sabe de los procesos anteriores y de la vacante nueva (BR-VIS-09 y 10). */
public interface RecontactScopePort {

  List<UUID> formerPostings(AccountId recruiter);

  boolean canInviteTo(AccountId recruiter, UUID jobPostingId);

  /** Sin exigir empresa: la vacante es suya, publicada y aceptando postulaciones (BR-VIS-12). */
  boolean canContactFor(AccountId recruiter, UUID jobPostingId);

  List<Posting> invitablePostings(AccountId recruiter);

  record Posting(UUID id, String title) {}
}
