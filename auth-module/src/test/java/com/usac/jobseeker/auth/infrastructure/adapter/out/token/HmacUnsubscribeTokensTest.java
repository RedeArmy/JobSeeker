package com.usac.jobseeker.auth.infrastructure.adapter.out.token;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.auth.domain.model.NotificationCategory;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/** Las fichas de baja se firman y cualquier otra cosa se rechaza igual (ADR-0022, decisión 6). */
class HmacUnsubscribeTokensTest {

  private final HmacUnsubscribeTokens tokens = new HmacUnsubscribeTokens("clave-de-prueba-larga");
  private final AccountId account = new AccountId(UUID.randomUUID());

  @Test
  void aTokenRoundTripsToItsAccountAndCategory() {
    String token = tokens.issue(account, NotificationCategory.INVITATIONS);

    var subject = tokens.verify(token).orElseThrow();
    assertThat(subject.account()).isEqualTo(account);
    assertThat(subject.category()).isEqualTo(NotificationCategory.INVITATIONS);
  }

  @Test
  void aTokenSignedWithAnotherKeyIsRejected() {
    String foreign =
        new HmacUnsubscribeTokens("otra-clave").issue(account, NotificationCategory.ACCOUNT);

    assertThat(tokens.verify(foreign)).isEmpty();
  }

  @Test
  void changingTheCategoryOrTheAccountBreaksTheSignature() {
    String token = tokens.issue(account, NotificationCategory.ACCOUNT);
    String swappedCategory = token.replace(".ACCOUNT.", ".INVITATIONS.");
    String swappedAccount = token.replace(account.toString(), UUID.randomUUID().toString());

    assertThat(tokens.verify(swappedCategory)).isEmpty();
    assertThat(tokens.verify(swappedAccount)).isEmpty();
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = {"x", "a.b", "a.b.c.d", "...", "no-es-una-ficha.ACCOUNT.firma"})
  void anythingThatIsNotATokenIsRejectedTheSameWay(String token) {
    assertThat(tokens.verify(token)).isEmpty();
  }

  @Test
  void anEmptyKeyIsRefusedBecauseItWouldMakeEveryTokenForgeable() {
    assertThatThrownBy(() -> new HmacUnsubscribeTokens(" "))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new HmacUnsubscribeTokens(null))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
