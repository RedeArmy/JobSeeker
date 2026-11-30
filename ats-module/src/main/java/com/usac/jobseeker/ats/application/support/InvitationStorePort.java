package com.usac.jobseeker.ats.application.support;

import com.usac.jobseeker.ats.domain.model.RecontactInvitation;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Puerto de salida de las invitaciones y de quiénes postularon a unas vacantes (BR-VIS-09). */
public interface InvitationStorePort {

  /** Las cuentas que postularon a alguna de esas vacantes, sin repetir, hasta `limit`. */
  List<AccountId> applicantsOf(Collection<UUID> jobPostingIds, int limit);

  /** Si ya postuló o ya fue invitado a esa vacante. */
  boolean alreadyInProcess(AccountId candidate, UUID jobPostingId);

  /** `false` si ya había una invitación para esa pareja. */
  boolean insert(RecontactInvitation invitation);

  Optional<RecontactInvitation> find(UUID id);

  /** Las pendientes del candidato, las más recientes primero. */
  List<RecontactInvitation> pendingOf(AccountId candidate);

  /** `PENDING → ACCEPTED` con su postulación, o `DECLINED` sin ella. */
  boolean decide(UUID id, RecontactInvitation.Status status, UUID applicationId, Instant at);
}
