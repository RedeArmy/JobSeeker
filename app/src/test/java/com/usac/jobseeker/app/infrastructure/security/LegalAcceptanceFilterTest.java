package com.usac.jobseeker.app.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.auth.domain.model.LegalDocument;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.model.Actor;
import com.usac.jobseeker.common.domain.model.Capability;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * TD-052: con documentos pendientes, la web lleva a la pantalla de aceptación y la API responde
 * 403; quien no los acepta puede siempre aceptarlos, cerrar sesión o eliminar su cuenta.
 */
class LegalAcceptanceFilterTest {

  private List<LegalDocument> pending =
      List.of(new LegalDocument(LegalDocument.Kind.TERMS, "v1", "https://legal.example/t"));

  private MockHttpServletRequest request(String path, boolean withActor) {
    MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
    if (withActor) {
      request.setAttribute(
          CurrentActor.ATTRIBUTE,
          new Actor(new AccountId(UUID.randomUUID()), Set.of(Capability.CANDIDATE)));
    }
    return request;
  }

  private MockFilterChain run(
      boolean browser, MockHttpServletRequest request, MockHttpServletResponse response)
      throws Exception {
    MockFilterChain chain = new MockFilterChain();
    new LegalAcceptanceFilter(query -> pending, browser).doFilter(request, response, chain);
    return chain;
  }

  @Test
  void aPendingWebNavigationIsRedirectedToTheAcceptanceScreen() throws Exception {
    var response = new MockHttpServletResponse();

    var chain = run(true, request("/app/home", true), response);

    assertThat(chain.getRequest()).isNull();
    assertThat(response.getRedirectedUrl()).isEqualTo("/app/legal/acceptance");
  }

  @Test
  void aPendingHtmxRequestIsToldToNavigate() throws Exception {
    var request = request("/app/applications", true);
    request.addHeader("HX-Request", "true");
    var response = new MockHttpServletResponse();

    run(true, request, response);

    assertThat(response.getStatus()).isEqualTo(403);
    assertThat(response.getHeader("HX-Redirect")).isEqualTo("/app/legal/acceptance");
  }

  @Test
  void aPendingApiCallIsRefusedWithItsCode() throws Exception {
    var response = new MockHttpServletResponse();

    run(false, request("/api/v1/me", true), response);

    assertThat(response.getStatus()).isEqualTo(403);
    assertThat(response.getContentAsString()).contains("LEGAL_ACCEPTANCE_REQUIRED");
  }

  // BR-DATA-02: quien no acepta puede irse; y sin cuenta resuelta no hay nada que comprobar.
  @Test
  void theWayOutAndAnonymousRequestsAreNeverBlocked() throws Exception {
    for (String path :
        List.of(
            "/app/legal/acceptance",
            "/app/logout",
            "/app/account/deletion",
            "/api/v1/me/deletion-request")) {
      assertThat(run(true, request(path, true), new MockHttpServletResponse()).getRequest())
          .as(path)
          .isNotNull();
    }
    assertThat(run(true, request("/app/home", false), new MockHttpServletResponse()).getRequest())
        .isNotNull();
  }

  @Test
  void withNothingPendingTheRequestGoesOn() throws Exception {
    pending = List.of();

    assertThat(run(false, request("/api/v1/me", true), new MockHttpServletResponse()).getRequest())
        .isNotNull();
  }
}
