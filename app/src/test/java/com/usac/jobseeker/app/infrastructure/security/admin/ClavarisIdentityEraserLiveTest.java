package com.usac.jobseeker.app.infrastructure.security.admin;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.auth.application.usecase.eraseclavarisidentity.IdentityErasurePort.Outcome;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.net.URI;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/**
 * La cascada contra un Clavaris **real** (BR-DATA-06, ADR-0013): solo corre si se le dan las
 * variables `CLAVARIS_LIVE_*`, porque **borra de verdad** la cuenta que se le indica. Sirve para
 * validar la Secret Key de cada entorno antes de confiarle el lote (`tdd/account-lifecycle.md` §6).
 *
 * <ul>
 *   <li>`CLAVARIS_LIVE_ADMIN_BASE_URL`, `CLAVARIS_LIVE_DELETE_KEY_ID`,
 *       `CLAVARIS_LIVE_DELETE_KEY_SECRET`: la misma configuración que usará la aplicación;
 *   <li>`CLAVARIS_LIVE_ACCOUNT_TO_DELETE`: una cuenta **desechable** de la organización;
 *   <li>`CLAVARIS_LIVE_FOREIGN_ACCOUNT`: una cuenta de otra organización, que no debe tocarse.
 * </ul>
 */
@EnabledIfEnvironmentVariable(named = "CLAVARIS_LIVE_ACCOUNT_TO_DELETE", matches = ".+")
class ClavarisIdentityEraserLiveTest {

  private static String env(String name) {
    String value = System.getenv(name);
    assertThat(value).as(name).isNotBlank();
    return value;
  }

  private final ClavarisIdentityEraser eraser =
      new ClavarisIdentityEraser(
          new ClavarisAdminProperties(
              URI.create(env("CLAVARIS_LIVE_ADMIN_BASE_URL")),
              env("CLAVARIS_LIVE_DELETE_KEY_ID"),
              env("CLAVARIS_LIVE_DELETE_KEY_SECRET"),
              false,
              Duration.ofSeconds(5),
              Duration.ofSeconds(15)));

  // Lo que el caso de uso supone (D4): 2xx la primera vez; después, 403 igual que una ajena.
  @Test
  void theSecretKeyDeletesItsOwnAccountOnceAndNeverAnotherOrganizations() {
    AccountId own = new AccountId(UUID.fromString(env("CLAVARIS_LIVE_ACCOUNT_TO_DELETE")));
    AccountId foreign = new AccountId(UUID.fromString(env("CLAVARIS_LIVE_FOREIGN_ACCOUNT")));

    assertThat(eraser.erase(foreign)).isEqualTo(Outcome.REFUSED);
    assertThat(eraser.erase(own)).isEqualTo(Outcome.ERASED);
    assertThat(eraser.erase(own)).isEqualTo(Outcome.REFUSED);
    assertThat(eraser.erase(new AccountId(UUID.randomUUID()))).isEqualTo(Outcome.REFUSED);
  }
}
