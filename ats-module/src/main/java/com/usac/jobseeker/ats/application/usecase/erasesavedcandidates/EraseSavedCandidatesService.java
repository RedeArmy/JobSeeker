package com.usac.jobseeker.ats.application.usecase.erasesavedcandidates;

import com.usac.jobseeker.ats.application.support.SavedCandidateStorePort;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/** Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). */
public class EraseSavedCandidatesService implements EraseSavedCandidatesUseCase {

  private final SavedCandidateStorePort store;

  public EraseSavedCandidatesService(SavedCandidateStorePort store) {
    this.store = Objects.requireNonNull(store, "store");
  }

  @Override
  @Transactional
  public void execute(AccountId account) {
    store.eraseOf(account);
  }
}
