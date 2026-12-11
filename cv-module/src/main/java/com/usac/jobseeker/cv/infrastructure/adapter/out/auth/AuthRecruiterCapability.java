package com.usac.jobseeker.cv.infrastructure.adapter.out.auth;

import com.usac.jobseeker.auth.application.usecase.resolveactor.ActorResolution;
import com.usac.jobseeker.auth.application.usecase.resolveactor.ResolveActorQuery;
import com.usac.jobseeker.auth.application.usecase.resolveactor.ResolveActorUseCase;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.model.Capability;
import com.usac.jobseeker.cv.application.usecase.saverecruiterprofile.RecruiterCapabilityPort;
import org.springframework.stereotype.Component;

/**
 * Pregunta a `auth` por la capacidad de reclutador con su caso de uso público: `cv` nunca lee la
 * tabla `accounts` (ARCH-04). Una cuenta que no puede actuar se trata como sin capacidad.
 */
@Component
public class AuthRecruiterCapability implements RecruiterCapabilityPort {

  private final ResolveActorUseCase resolveActor;

  public AuthRecruiterCapability(ResolveActorUseCase resolveActor) {
    this.resolveActor = resolveActor;
  }

  @Override
  public boolean isRecruiter(AccountId accountId) {
    return resolveActor.execute(new ResolveActorQuery(accountId))
            instanceof ActorResolution.Resolved(var actor)
        && actor.has(Capability.RECRUITER);
  }
}
