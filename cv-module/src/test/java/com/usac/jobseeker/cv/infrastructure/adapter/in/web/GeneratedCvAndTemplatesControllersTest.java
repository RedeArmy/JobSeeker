package com.usac.jobseeker.cv.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.error.FileRejectedException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.usecase.generatemycv.GeneratedCv;
import com.usac.jobseeker.cv.application.usecase.getmycv.CvFileView;
import com.usac.jobseeker.cv.application.usecase.managerecruitertemplates.ManageRecruiterTemplatesCommand;
import com.usac.jobseeker.cv.application.usecase.managerecruitertemplates.RecruiterTemplateView;
import java.security.Principal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.ui.ConcurrentModel;

/** El CV generado y las plantillas: traducción de entrada y salida, sin reglas propias. */
class GeneratedCvAndTemplatesControllersTest {

  private static final Instant NOW = Instant.parse("2026-12-11T10:00:00Z");

  private final UUID caller = UUID.randomUUID();
  private final Principal principal = caller::toString;
  private final List<Object> received = new ArrayList<>();
  private final RecruiterTemplateView view =
      new RecruiterTemplateView(
          UUID.randomUUID(), "Mi agencia", "Acme", "#112233", "#445566", "Pie", true, 2, NOW);

  private final GeneratedCvController api =
      new GeneratedCvController(
          account -> new GeneratedCv(new byte[] {'%', 'P'}, "CV Ana Pérez.pdf"),
          account -> new CvFileView(UUID.randomUUID(), "CV.pdf", "PDF", 2, NOW, true));
  private final GeneratedCvScreenController screen =
      new GeneratedCvScreenController(
          account -> new GeneratedCv(new byte[] {'%', 'P'}, "CV.pdf"),
          account -> new CvFileView(UUID.randomUUID(), "CV.pdf", "PDF", 2, NOW, true));
  private final RecruiterTemplatesController templatesApi =
      new RecruiterTemplatesController(
          account -> List.of(view),
          command -> {
            received.add(command);
            return List.of(view);
          });
  private final RecruiterTemplatesScreenController templatesScreen =
      new RecruiterTemplatesScreenController(
          account -> List.of(view),
          command -> {
            received.add(command);
            return List.of(view);
          });

  @Test
  void theGeneratedCvIsDownloadedAsAnAttachmentWithAFixedTypeAndNoCache() {
    var response = api.download(principal);

    assertThat(response.getHeaders().getContentType()).hasToString("application/pdf");
    assertThat(response.getHeaders().getFirst(HttpHeaders.CACHE_CONTROL)).isEqualTo("no-store");
    assertThat(response.getHeaders().getFirst("X-Content-Type-Options")).isEqualTo("nosniff");
    assertThat(response.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION))
        .startsWith("attachment;")
        .contains("CV");
    assertThat(response.getBody()).containsExactly('%', 'P');
    assertThat(screen.download(principal).getBody()).containsExactly('%', 'P');
  }

  @Test
  void savingAsAVersionAnswersCreatedWithTheCurrentVersion() {
    var response = api.saveAsVersion(principal);

    assertThat(response.getStatusCode().value()).isEqualTo(201);
    assertThat(response.getBody().current()).isTrue();
    assertThat(screen.saveAsVersion(principal))
        .isEqualTo("redirect:/app/candidate-cv?generated=ok");
  }

  @Test
  void theScreenTranslatesARefusedSaveToAFixedCode() {
    assertThat(
            screen.rejected(new FileRejectedException(FileRejectedException.Reason.LIMIT_REACHED)))
        .endsWith("generated=limit");
    assertThat(screen.rejected(new FileRejectedException(FileRejectedException.Reason.TOO_LARGE)))
        .endsWith("generated=rejected");
  }

  @Test
  void theTemplatesApiTranslatesEveryActionWithTheAccountFromTheToken() {
    var id = view.id().toString();

    assertThat(templatesApi.mine(principal))
        .singleElement()
        .extracting("name")
        .isEqualTo("Mi agencia");
    templatesApi.create(
        principal, new RecruiterTemplatesController.Request("N", "D", "#112233", null, "P", null));
    templatesApi.update(
        principal, id, new RecruiterTemplatesController.Request("N", null, null, null, null, 2L));
    templatesApi.delete(principal, id);
    templatesApi.removeLogo(principal, id);
    templatesApi.setLogo(principal, id, WebFakes.file("l.png", new byte[] {1}, false));

    assertThat(received)
        .extracting(c -> c.getClass().getSimpleName())
        .containsExactly("Create", "Update", "Delete", "RemoveLogo", "SetLogo");
    assertThat(((ManageRecruiterTemplatesCommand) received.getFirst()).owner())
        .isEqualTo(new AccountId(caller));
  }

  @Test
  void theTemplatesApiRequiresTheVersionTheFileAndAValidIdentifier() {
    var body = new RecruiterTemplatesController.Request("N", null, null, null, null, null);
    var id = view.id().toString();

    assertThatThrownBy(() -> templatesApi.update(principal, id, body))
        .isInstanceOf(ValidationFailedException.class);
    assertThatThrownBy(() -> templatesApi.setLogo(principal, id, null))
        .isInstanceOf(ValidationFailedException.class);
    assertThatThrownBy(() -> templatesApi.delete(principal, "no-es-uuid"))
        .isInstanceOf(NotFoundException.class);
  }

  @Test
  void theTemplatesScreenRedirectsAndTranslatesErrorsToFixedTexts() {
    var model = new ConcurrentModel();
    var id = view.id().toString();

    assertThat(templatesScreen.page(principal, null, model)).isEqualTo("cv/recruiter-templates");
    assertThat(model.getAttribute("error")).isNull();
    for (String code : List.of("invalid", "full", "stale", "logo", "file")) {
      var coded = new ConcurrentModel();
      templatesScreen.page(principal, code, coded);
      assertThat(coded.getAttribute("error")).asString().isNotBlank();
    }
    var unknown = new ConcurrentModel();
    templatesScreen.page(principal, "<script>", unknown);
    assertThat(unknown.getAttribute("error")).isNull();

    assertThat(templatesScreen.create(principal, "N", null, null, null, null))
        .isEqualTo("redirect:/app/recruiter-templates");
    assertThat(templatesScreen.update(principal, id, "N", null, null, null, null, 2))
        .isEqualTo("redirect:/app/recruiter-templates");
    assertThat(templatesScreen.delete(principal, id))
        .isEqualTo("redirect:/app/recruiter-templates");
    assertThat(templatesScreen.removeLogo(principal, id))
        .isEqualTo("redirect:/app/recruiter-templates");
    assertThat(templatesScreen.setLogo(principal, id, null)).endsWith("?error=file");
    assertThat(
            templatesScreen.setLogo(principal, id, WebFakes.file("l.png", new byte[] {1}, false)))
        .isEqualTo("redirect:/app/recruiter-templates");
    assertThat(templatesScreen.stale()).endsWith("?error=stale");
    assertThat(templatesScreen.rejected()).endsWith("?error=logo");
    assertThat(
            templatesScreen.invalid(
                new ValidationFailedException(
                    List.of(
                        new com.usac.jobseeker.common.domain.error.FieldViolation(
                            "templates", "TOO_MANY")))))
        .endsWith("?error=full");
    assertThat(
            templatesScreen.invalid(
                new ValidationFailedException(
                    List.of(
                        new com.usac.jobseeker.common.domain.error.FieldViolation(
                            "name", "REQUIRED")))))
        .endsWith("?error=invalid");
  }
}
