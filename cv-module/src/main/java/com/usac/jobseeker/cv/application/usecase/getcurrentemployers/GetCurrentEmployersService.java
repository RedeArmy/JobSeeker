package com.usac.jobseeker.cv.application.usecase.getcurrentemployers;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). */
public class GetCurrentEmployersService implements GetCurrentEmployersUseCase {

  private final CurrentEmployersPort employers;
  private final Clock clock;

  public GetCurrentEmployersService(CurrentEmployersPort employers, Clock clock) {
    this.employers = Objects.requireNonNull(employers, "employers");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  @Transactional(readOnly = true)
  public Map<AccountId, Set<UUID>> execute(Collection<AccountId> accounts) {
    if (accounts.isEmpty()) {
      return Map.of();
    }
    return employers.activeOn(LocalDate.now(clock), accounts);
  }
}
