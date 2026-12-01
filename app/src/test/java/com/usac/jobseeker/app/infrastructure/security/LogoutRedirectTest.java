package com.usac.jobseeker.app.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.net.URI;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.util.UriComponentsBuilder;

/** Cierre de sesión iniciado por la aplicación (ADR-0020), contra un emisor falso. */
class LogoutRedirectTest extends SharedIssuerIntegrationTest {

  @Autowired private MockMvc mvc;
  @Autowired private ClientRegistrationRepository clients;

  @Test
  void loggingOutEndsTheClavarisSessionAndAsksToComeBackToTheFrontPage() throws Exception {
    MvcResult result =
        mvc.perform(
                post("/app/logout")
                    .with(oidcLogin().clientRegistration(clients.findByRegistrationId("clavaris")))
                    .with(csrf()))
            .andReturn();

    URI location = URI.create(result.getResponse().getHeader("Location"));
    assertThat(location.toString()).startsWith(ISSUER.issuerUri() + "/connect/logout");
    assertThat(UriComponentsBuilder.fromUri(location).build().getQueryParams().toSingleValueMap())
        .containsKey("id_token_hint")
        .containsEntry("post_logout_redirect_uri", "http://localhost/");
  }
}
