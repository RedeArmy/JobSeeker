package com.usac.jobseeker.app.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.usac.jobseeker.common.application.features.FeatureFlags;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Las banderas de punta a punta (ADR-0033, `tdd/feature-flags.md`): un operador las cambia por la
 * API y por la pantalla, queda auditado, el puerto lo ve al momento, y para los demás no existen.
 * Cada prueba usa su propia bandera para no depender del orden.
 */
class FeatureFlagsIntegrationTest extends SharedIssuerIntegrationTest {

  private static final String API = "/api/v1/admin/feature-flags";

  @Autowired private MockMvc mvc;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private FeatureFlagsPort flags;

  private String flag;

  @BeforeEach
  void newFlag() {
    flag = "test-" + UUID.randomUUID().toString().substring(0, 8);
    jdbc.update(
        "insert into feature_flags (name, state, description) values (?, 'OFF', 'prueba')", flag);
  }

  private String bearer(UUID account) {
    return "Bearer "
        + KEYS.token(ISSUER.issuerUri(), Instant.now()).subject(account.toString()).build();
  }

  private String stateOf(String name) {
    return jdbc.queryForObject(
        "select state from feature_flags where name = ?", String.class, name);
  }

  private long audits(String name) {
    return jdbc.queryForObject(
        "select count(*) from audit_log where action = 'FEATURE_FLAG_CHANGED'"
            + " and details ->> 'flag' = ?",
        Long.class,
        name);
  }

  @Test
  void everyFlagOfTheCatalogIsSeededAndNothingButTestFlagsIsOutsideIt() {
    List<String> names = jdbc.queryForList("select name from feature_flags", String.class);

    assertThat(names).containsAll(FeatureFlags.CATALOG.keySet());
    assertThat(names)
        .filteredOn(n -> !n.startsWith("test-"))
        .containsExactlyInAnyOrderElementsOf(FeatureFlags.CATALOG.keySet());
  }

  @Test
  void anOperatorTurnsAFlagOnThroughTheApiAndThePortSeesItAtOnce() throws Exception {
    mvc.perform(
            put(API + "/" + flag)
                .header("Authorization", bearer(OPERATOR))
                .contentType("application/json")
                .content("{\"state\":\"ON\"}"))
        .andExpect(status().isNoContent());

    assertThat(stateOf(flag)).isEqualTo("ON");
    assertThat(flags.isEnabled(flag)).isTrue();
    assertThat(audits(flag)).isOne();

    // El mismo estado otra vez no cambia nada ni se audita.
    mvc.perform(
            put(API + "/" + flag)
                .header("Authorization", bearer(OPERATOR))
                .contentType("application/json")
                .content("{\"state\":\"ON\"}"))
        .andExpect(status().isNoContent());
    assertThat(audits(flag)).isOne();

    mvc.perform(get(API).header("Authorization", bearer(OPERATOR)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[?(@.name == '" + flag + "')].state").value("ON"));
  }

  @Test
  void aPilotReachesOnlyItsAccountsAndTheAuditNeverNamesThem() throws Exception {
    UUID pilot = UUID.randomUUID();
    mvc.perform(
            put(API + "/" + flag)
                .header("Authorization", bearer(OPERATOR))
                .contentType("application/json")
                .content("{\"state\":\"PILOT\"}"))
        .andExpect(status().isNoContent());
    mvc.perform(
            put(API + "/" + flag + "/accounts/" + pilot).header("Authorization", bearer(OPERATOR)))
        .andExpect(status().isNoContent());

    assertThat(flags.isEnabledFor(flag, new AccountId(pilot))).isTrue();
    assertThat(flags.isEnabledFor(flag, new AccountId(UUID.randomUUID()))).isFalse();
    assertThat(
            jdbc.queryForObject(
                "select count(*) from audit_log where details::text like ?",
                Long.class,
                "%" + pilot + "%"))
        .isZero();

    mvc.perform(
            delete(API + "/" + flag + "/accounts/" + pilot)
                .header("Authorization", bearer(OPERATOR)))
        .andExpect(status().isNoContent());
    assertThat(flags.isEnabledFor(flag, new AccountId(pilot))).isFalse();
  }

  @Test
  void forAnyoneElseFlagsDoNotExistAndNothingChanges() throws Exception {
    UUID stranger = UUID.randomUUID();
    jdbc.update("insert into accounts (id, is_candidate_enabled) values (?, true)", stranger);

    mvc.perform(get(API).header("Authorization", bearer(stranger)))
        .andExpect(status().isNotFound());
    mvc.perform(
            put(API + "/" + flag)
                .header("Authorization", bearer(stranger))
                .contentType("application/json")
                .content("{\"state\":\"ON\"}"))
        .andExpect(status().isNotFound());

    assertThat(stateOf(flag)).isEqualTo("OFF");
  }

  @Test
  void anUnknownFlagIs404AndAnUnknownStateIsAValidationError() throws Exception {
    mvc.perform(
            put(API + "/no-existe")
                .header("Authorization", bearer(OPERATOR))
                .contentType("application/json")
                .content("{\"state\":\"ON\"}"))
        .andExpect(status().isNotFound());
    mvc.perform(
            put(API + "/" + flag)
                .header("Authorization", bearer(OPERATOR))
                .contentType("application/json")
                .content("{\"state\":\"A_VECES\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"));
  }

  @Test
  void aMalformedPilotAccountOnTheScreenIsRejectedWithoutChangingAnything() throws Exception {
    mvc.perform(
            post("/app/operator/feature-flags/" + flag + "/accounts")
                .with(oidcLogin().idToken(t -> t.subject(OPERATOR.toString())))
                .with(csrf())
                .param("accountId", "no-es-un-uuid"))
        .andExpect(status().isBadRequest());

    assertThat(
            jdbc.queryForObject(
                "select count(*) from feature_flag_accounts where flag_name = ?", Long.class, flag))
        .isZero();
  }

  @Test
  void theScreenListsTheFlagsAndChangesThemWithCsrf() throws Exception {
    mvc.perform(
            get("/app/operator/feature-flags")
                .with(oidcLogin().idToken(t -> t.subject(OPERATOR.toString()))))
        .andExpect(status().isOk())
        .andExpect(content().string(Matchers.containsString(flag)));

    mvc.perform(
            post("/app/operator/feature-flags/" + flag + "/state")
                .with(oidcLogin().idToken(t -> t.subject(OPERATOR.toString())))
                .with(csrf())
                .param("state", "PILOT"))
        .andExpect(status().is3xxRedirection());

    assertThat(stateOf(flag)).isEqualTo("PILOT");

    UUID stranger = UUID.randomUUID();
    mvc.perform(
            get("/app/operator/feature-flags")
                .with(oidcLogin().idToken(t -> t.subject(stranger.toString()))))
        .andExpect(status().isNotFound());
  }
}
