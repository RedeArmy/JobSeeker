package com.usac.jobseeker.job.application.support;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.domain.model.CandidateInvitation;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Puerto de salida: las invitaciones vigentes de `candidate_invitations` (BR-ELIG-09 a 13). */
public interface CandidateInvitationStorePort extends InvitationLookupPort {

  Optional<CandidateInvitation> findActive(JobPostingId posting, UUID candidateProfileId);

  /** Falso si ya había una vigente para la pareja: la carrera la gana la primera. */
  boolean insert(CandidateInvitation invitation);

  /** Falso si ya no estaba vigente. */
  boolean revoke(UUID invitationId, Instant at);

  List<CandidateInvitation> findActiveByPosting(JobPostingId posting);

  List<CandidateInvitation> findActiveByCandidate(AccountId candidate);

  /** Quiénes de la lista tienen una invitación vigente para la vacante, en una consulta. */
  Set<AccountId> invitedAmong(JobPostingId posting, Collection<AccountId> candidates);
}
