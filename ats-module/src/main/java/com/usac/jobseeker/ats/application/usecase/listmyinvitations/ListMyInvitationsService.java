package com.usac.jobseeker.ats.application.usecase.listmyinvitations;

import com.usac.jobseeker.ats.application.support.ActorCapabilityPort;
import com.usac.jobseeker.ats.application.support.InvitationStorePort;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.List;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/** Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). */
public class ListMyInvitationsService implements ListMyInvitationsUseCase {

  private final ActorCapabilityPort capabilities;
  private final InvitationStorePort store;

  public ListMyInvitationsService(ActorCapabilityPort capabilities, InvitationStorePort store) {
    this.capabilities = Objects.requireNonNull(capabilities, "capabilities");
    this.store = Objects.requireNonNull(store, "store");
  }

  @Override
  @Transactional(readOnly = true)
  public List<Invitation> execute(AccountId candidate) {
    if (!capabilities.isCandidate(candidate)) {
      throw new ForbiddenCapabilityException();
    }
    return store.pendingOf(candidate).stream()
        .map(i -> new Invitation(i.id(), i.jobPostingId(), i.createdAt(), i.origin().name()))
        .toList();
  }
}
