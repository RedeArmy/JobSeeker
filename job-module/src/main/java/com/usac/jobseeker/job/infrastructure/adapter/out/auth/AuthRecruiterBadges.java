package com.usac.jobseeker.job.infrastructure.adapter.out.auth;

import com.usac.jobseeker.auth.application.usecase.getrecruiterbadge.GetRecruiterBadgeUseCase;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.model.RecruiterBadge;
import com.usac.jobseeker.job.application.support.RecruiterBadgePort;
import org.springframework.stereotype.Component;

/**
 * Pregunta a `auth` por la insignia con su caso de uso público: `job` nunca lee las tablas de
 * verificación (ARCH-04). Se registra a sí mismo como componente porque es el único lugar donde
 * `job` puede nombrar un tipo de `auth`.
 */
@Component
public class AuthRecruiterBadges implements RecruiterBadgePort {

  private final GetRecruiterBadgeUseCase badges;

  public AuthRecruiterBadges(GetRecruiterBadgeUseCase badges) {
    this.badges = badges;
  }

  @Override
  public RecruiterBadge badgeOf(AccountId account) {
    return badges.of(account);
  }
}
