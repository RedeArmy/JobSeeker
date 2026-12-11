package com.usac.jobseeker.auth.infrastructure.adapter.out.token;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class HmacRecruiterEmailTokensTest {

  private final HmacRecruiterEmailTokens tokens = new HmacRecruiterEmailTokens("clave-de-prueba");
  private final UUID challenge = UUID.randomUUID();
  private final AccountId account = new AccountId(UUID.randomUUID());

  @Test
  void aTokenRoundTripsToItsChallengeAndAccount() {
    var subject = tokens.verify(tokens.issue(challenge, account)).orElseThrow();

    assertThat(subject.challengeId()).isEqualTo(challenge);
    assertThat(subject.account()).isEqualTo(account);
  }

  @Test
  void anyTamperingOrForeignKeyMakesTheTokenInvalid() {
    String token = tokens.issue(challenge, account);
    String swapped = token.replace(account.value().toString(), UUID.randomUUID().toString());
    String broken = token.substring(0, token.length() - 2) + "xx";

    assertThat(tokens.verify(swapped)).isEmpty();
    assertThat(tokens.verify(broken)).isEmpty();
    assertThat(new HmacRecruiterEmailTokens("otra-clave").verify(token)).isEmpty();
    for (String bad : new String[] {null, "", "a.b", "a.b.c.d", "no-es-ficha"}) {
      assertThat(tokens.verify(bad)).isEmpty();
    }
  }

  // Una ficha de baja de correos usa la misma clave y jamás vale como de verificación.
  @Test
  void theSignatureCarriesItsOwnDomainSoAnotherKindOfTokenNeverValidates() {
    String body = challenge + "." + account.value();
    String unsubscribeLike =
        body
            + "."
            + new HmacUnsubscribeTokens("clave-de-prueba")
                .issue(account, com.usac.jobseeker.auth.domain.model.NotificationCategory.ACCOUNT)
                .split("\\.")[2];

    assertThat(tokens.verify(unsubscribeLike)).isEmpty();
  }

  @Test
  void anEmptyKeyIsRefused() {
    assertThatThrownBy(() -> new HmacRecruiterEmailTokens(" "))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
