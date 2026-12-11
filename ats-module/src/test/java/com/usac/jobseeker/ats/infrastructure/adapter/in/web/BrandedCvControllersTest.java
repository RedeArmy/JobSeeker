package com.usac.jobseeker.ats.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.ats.application.support.BrandedCvPort;
import com.usac.jobseeker.ats.application.usecase.generatebrandedcv.GenerateBrandedCvQuery;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.security.Principal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.ui.ConcurrentModel;

/**
 * El CV de marca: la casilla de contacto nace sin marcar y el PDF sale con tipo fijo y sin caché.
 */
class BrandedCvControllersTest {

  private final UUID caller = UUID.randomUUID();
  private final Principal principal = caller::toString;
  private final UUID application = UUID.randomUUID();
  private final UUID template = UUID.randomUUID();
  private final List<GenerateBrandedCvQuery> asked = new ArrayList<>();

  private final BrandedCvController api =
      new BrandedCvController(
          query -> {
            asked.add(query);
            return new BrandedCvPort.Rendered(new byte[] {'%', 'P'}, "CV Luis.pdf");
          },
          (recruiter, id) -> List.of(new BrandedCvPort.Template(template, "Mi agencia")));
  private final BrandedCvScreenController screen =
      new BrandedCvScreenController(
          query -> {
            asked.add(query);
            return new BrandedCvPort.Rendered(new byte[] {'%', 'P'}, "CV Luis.pdf");
          },
          (recruiter, id) -> List.of(new BrandedCvPort.Template(template, "Mi agencia")));

  @Test
  void theApiNeverIncludesContactUnlessTheBodyAsksForIt() {
    api.generate(
        principal,
        application.toString(),
        new BrandedCvController.Request(template.toString(), null));
    api.generate(
        principal,
        application.toString(),
        new BrandedCvController.Request(template.toString(), true));

    assertThat(asked)
        .extracting(GenerateBrandedCvQuery::includeContact)
        .containsExactly(false, true);
    assertThat(asked.getFirst().recruiter()).isEqualTo(new AccountId(caller));
  }

  @Test
  void thePdfIsAnAttachmentWithAFixedTypeAndNoCache() {
    var response =
        api.generate(
            principal,
            application.toString(),
            new BrandedCvController.Request(template.toString(), false));

    assertThat(response.getHeaders().getContentType()).hasToString("application/pdf");
    assertThat(response.getHeaders().getFirst(HttpHeaders.CACHE_CONTROL)).isEqualTo("no-store");
    assertThat(response.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION))
        .startsWith("attachment;");
  }

  @Test
  void theApiRequiresATemplateAndValidIdentifiers() {
    String id = application.toString();

    var input2 = new BrandedCvController.Request(null, false);
    assertThatThrownBy(() -> api.generate(principal, id, input2))
        .isInstanceOf(ValidationFailedException.class);
    assertThatThrownBy(() -> api.generate(principal, id, null))
        .isInstanceOf(ValidationFailedException.class);
    var input1 = new BrandedCvController.Request("no-es-uuid", false);
    assertThatThrownBy(() -> api.generate(principal, id, input1))
        .isInstanceOf(NotFoundException.class);
    assertThat(api.templates(principal, id))
        .singleElement()
        .extracting("name")
        .isEqualTo("Mi agencia");
  }

  @Test
  void theScreenOffersTheFormAndTheCheckboxIsOffByDefault() {
    var model = new ConcurrentModel();

    assertThat(screen.form(principal, application.toString(), model))
        .isEqualTo("ats/branded-cv :: form");
    assertThat(model.getAttribute("applicationId")).isEqualTo(application.toString());

    screen.generate(principal, application.toString(), template.toString(), false);
    screen.generate(principal, application.toString(), template.toString(), true);
    assertThat(asked)
        .extracting(GenerateBrandedCvQuery::includeContact)
        .containsExactly(false, true);
  }
}
