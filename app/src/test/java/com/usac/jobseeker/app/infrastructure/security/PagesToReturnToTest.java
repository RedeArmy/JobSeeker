package com.usac.jobseeker.app.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.web.savedrequest.RequestCache;

/** Qué petición sin sesión se recuerda para abrirla tras iniciar sesión (ADR-0020, enmienda 1). */
class PagesToReturnToTest {

  private final RequestCache cache = SecurityConfiguration.pagesToReturnTo();

  private boolean remembered(MockHttpServletRequest request) {
    cache.saveRequest(request, new MockHttpServletResponse());
    return cache.getRequest(request, new MockHttpServletResponse()) != null;
  }

  private static MockHttpServletRequest request(String method, String path) {
    MockHttpServletRequest request = new MockHttpServletRequest(method, path);
    request.setQueryString("q=java");
    return request;
  }

  @Test
  void aPageOfTheAppIsRememberedWithItsQuery() {
    MockHttpServletRequest page = request("GET", "/app/jobs");

    assertThat(remembered(page)).isTrue();
    assertThat(cache.getRequest(page, new MockHttpServletResponse()).getRedirectUrl())
        .contains("/app/jobs?q=java");
  }

  @Test
  void anHtmxFragmentIsNotRememberedBecauseItWouldShowLoose() {
    MockHttpServletRequest fragment = request("GET", "/app/jobs");
    fragment.addHeader("HX-Request", "true");

    assertThat(remembered(fragment)).isFalse();
  }

  @Test
  void aSubmissionIsNotRememberedBecauseItCannotBeReplayedAsAPage() {
    assertThat(remembered(request("POST", "/app/notices/read"))).isFalse();
  }

  @Test
  void whatIsOutsideTheAppIsNotRemembered() {
    assertThat(remembered(request("GET", "/favicon.ico"))).isFalse();
  }
}
