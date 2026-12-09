package com.usac.jobseeker.app.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.app.InfrastructureTestConfiguration;
import com.usac.jobseeker.auth.application.usecase.provisionaccount.ProvisionAccountCommand;
import com.usac.jobseeker.auth.application.usecase.provisionaccount.ProvisionAccountUseCase;
import com.usac.jobseeker.auth.application.usecase.resolveactor.ActorResolution;
import com.usac.jobseeker.auth.application.usecase.resolveactor.ResolveActorQuery;
import com.usac.jobseeker.auth.application.usecase.resolveactor.ResolveActorUseCase;
import com.usac.jobseeker.auth.domain.model.IdentityStatus;
import com.usac.jobseeker.auth.infrastructure.adapter.out.persistence.JdbcIdentityStateRepository;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * TD-073 con los beans reales y la memoria entre peticiones encendida: recuerda de verdad, y el
 * cambio que escribe el adaptador de `auth` la invalida sin que ningún caso de uso lo avise. Sin
 * esto, un borrado de identidad seguiría pasando como «cuenta activa» hasta que venza el plazo.
 */
@SpringBootTest(properties = "jobseeker.auth.actor-cache.ttl=60s")
@Import(InfrastructureTestConfiguration.class)
class ActorCacheIntegrationTest {

  @Autowired private ProvisionAccountUseCase provision;
  @Autowired private ResolveActorUseCase resolve;
  @Autowired private JdbcIdentityStateRepository identity;
  @Autowired private JdbcTemplate jdbc;

  @Test
  void theAccountIsRememberedAcrossRequestsButAChangeFromThisInstanceIsSeenAtOnce() {
    AccountId id = new AccountId(UUID.randomUUID());
    provision.execute(new ProvisionAccountCommand(id));
    assertThat(resolve.execute(new ResolveActorQuery(id)))
        .isInstanceOf(ActorResolution.Resolved.class);

    // Un cambio por fuera del adaptador (como haría otra instancia) no se ve hasta que venza el
    // plazo:
    // es la obsolescencia máxima aceptada.
    jdbc.update("update accounts set is_recruiter_enabled = true where id = ?", id.value());
    ActorResolution cached = resolve.execute(new ResolveActorQuery(id));
    assertThat(((ActorResolution.Resolved) cached).actor().capabilities())
        .isNotEmpty()
        .as("sigue la versión recordada")
        .doesNotContain(com.usac.jobseeker.common.domain.model.Capability.RECRUITER);

    // Un cambio que escribe el adaptador avisa y se ve al instante.
    identity.applyIdentityEvent(id, IdentityStatus.DELETED, Instant.now(), UUID.randomUUID());
    assertThat(resolve.execute(new ResolveActorQuery(id)))
        .isEqualTo(new ActorResolution.Rejected(ActorResolution.Reason.IDENTITY_DELETED));
  }
}
