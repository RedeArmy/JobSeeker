package com.usac.jobseeker.job.infrastructure.adapter.out.auth;

import com.usac.jobseeker.auth.application.usecase.getsuccessionplan.GetSuccessionPlanUseCase;
import com.usac.jobseeker.auth.application.usecase.notifyaccount.NotifyAccountUseCase;
import com.usac.jobseeker.auth.application.usecase.resolveactor.ActorResolution;
import com.usac.jobseeker.auth.application.usecase.resolveactor.ResolveActorQuery;
import com.usac.jobseeker.auth.application.usecase.resolveactor.ResolveActorUseCase;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.support.SuccessionPort;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Empresas, respaldos y estado de la cuenta, preguntados a `auth` por sus casos de uso (ARCH-04).
 */
@Component
public class AuthSuccession implements SuccessionPort {

  private final GetSuccessionPlanUseCase plans;
  private final ResolveActorUseCase actors;
  private final NotifyAccountUseCase notices;

  public AuthSuccession(
      GetSuccessionPlanUseCase plans, ResolveActorUseCase actors, NotifyAccountUseCase notices) {
    this.plans = plans;
    this.actors = actors;
    this.notices = notices;
  }

  @Override
  public Plan plan(AccountId account) {
    var plan = plans.execute(account);
    return new Plan(plan.companyId(), plan.backup());
  }

  @Override
  public boolean canReceive(AccountId backup, UUID companyId) {
    return plans.canReceive(backup, companyId);
  }

  @Override
  public Standing standing(AccountId account) {
    return switch (actors.execute(new ResolveActorQuery(account))) {
      case ActorResolution.Resolved _ -> Standing.ACTIVE;
      case ActorResolution.Rejected(var reason) ->
          reason == ActorResolution.Reason.PENDING_DELETION
              ? Standing.PENDING_DELETION
              : Standing.GONE;
    };
  }

  @Override
  public void notify(AccountId account, String noticeType) {
    notices.execute(account, noticeType);
  }
}
