package com.usac.jobseeker.app.infrastructure.security.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.time.Duration;
import org.junit.jupiter.api.Test;

/** BR-DATA-06: donde se exige, sin la Secret Key de borrado no se arranca. */
class ClavarisAdminConfigurationTest {

  private static ClavarisAdminProperties properties(String secret, boolean required) {
    return new ClavarisAdminProperties(
        URI.create("https://clavaris.example"),
        "sk_test_x",
        secret,
        required,
        Duration.ofSeconds(1),
        Duration.ofSeconds(1));
  }

  @Test
  void whereRequiredAMissingSecretStopsTheStartNamingTheVariablesAndNoValue() {
    var missing = properties("", true);

    assertThatThrownBy(() -> ClavarisAdminConfiguration.check(missing))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("CLAVARIS_SECRET_KEY_ACCOUNT_DELETE_SECRET")
        .hasMessageNotContaining("sk_test_x");
  }

  @Test
  void whereNotRequiredItOnlyWarnsAndAConfiguredKeyAlwaysStarts() {
    var configuration = new ClavarisAdminConfiguration();

    assertThat(configuration.identityErasurePort(properties(null, false))).isNotNull();
    assertThat(configuration.identityErasurePort(properties("secreto", true))).isNotNull();
  }
}
