package com.usac.jobseeker.auth.application.usecase.getrecruiterbadge;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.model.RecruiterBadge;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/** Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). */
public class GetRecruiterBadgeService implements GetRecruiterBadgeUseCase {

  private final RecruiterBadgeReadPort badges;

  public GetRecruiterBadgeService(RecruiterBadgeReadPort badges) {
    this.badges = Objects.requireNonNull(badges, "badges");
  }

  @Override
  @Transactional(readOnly = true)
  public RecruiterBadge of(AccountId account) {
    return resolve(java.util.List.of(account)).get(account);
  }

  @Override
  @Transactional(readOnly = true)
  public Map<AccountId, RecruiterBadge> ofAll(Collection<AccountId> accounts) {
    return resolve(accounts);
  }

  // Compartido por `of` y `ofAll` para no llamar un método transaccional desde otro (`this`).
  private Map<AccountId, RecruiterBadge> resolve(Collection<AccountId> accounts) {
    Map<AccountId, RecruiterBadge> found = badges.badgesOf(accounts);
    Map<AccountId, RecruiterBadge> all = new HashMap<>();
    for (AccountId account : accounts) {
      all.put(account, found.getOrDefault(account, RecruiterBadge.NONE));
    }
    return all;
  }
}
