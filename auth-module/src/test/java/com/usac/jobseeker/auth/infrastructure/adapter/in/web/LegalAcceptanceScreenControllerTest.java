package com.usac.jobseeker.auth.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.auth.application.usecase.acceptlegaldocuments.AcceptLegalDocumentsCommand;
import com.usac.jobseeker.auth.domain.model.LegalDocument;
import com.usac.jobseeker.auth.domain.model.LegalDocument.Kind;
import com.usac.jobseeker.common.domain.error.StaleStateException;
import java.security.Principal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.web.server.ResponseStatusException;

/** La pantalla solo traduce: qué mostrar, qué se aceptó y adónde volver. */
class LegalAcceptanceScreenControllerTest {

  private final Principal principal = UUID.randomUUID()::toString;
  private final List<AcceptLegalDocumentsCommand> accepted = new ArrayList<>();
  private List<LegalDocument> pending =
      List.of(
          new LegalDocument(Kind.TERMS, "v1", "https://legal.example/t"),
          new LegalDocument(Kind.PRIVACY, "p1", "https://legal.example/p"));
  private boolean stale;

  private final LegalAcceptanceScreenController controller =
      new LegalAcceptanceScreenController(
          query -> pending,
          command -> {
            if (stale) {
              throw new StaleStateException();
            }
            accepted.add(command);
          });

  @Test
  void thePendingDocumentsAreShownWithTheirLinksAndNothingPendingGoesHome() {
    var model = new ExtendedModelMap();

    assertThat(controller.show(principal, model)).isEqualTo("auth/legal-acceptance");
    @SuppressWarnings("unchecked")
    var shown = (List<LegalAcceptanceScreenController.Shown>) model.get("documents");
    assertThat(shown)
        .extracting(LegalAcceptanceScreenController.Shown::title)
        .containsExactly("Términos y condiciones", "Política de privacidad");
    assertThat(shown)
        .extracting(LegalAcceptanceScreenController.Shown::value)
        .containsExactly("TERMS@v1", "PRIVACY@p1");
    pending = List.of();
    assertThat(controller.show(principal, new ExtendedModelMap())).isEqualTo("redirect:/app/home");
  }

  @Test
  void acceptingRecordsWhatWasShownAndGoesHome() {
    String view =
        controller.accept(
            principal, List.of("TERMS@v1", "privacy@p1"), "yes", new ExtendedModelMap());

    assertThat(view).isEqualTo("redirect:/app/home");
    assertThat(accepted)
        .singleElement()
        .satisfies(
            c ->
                assertThat(c.shown())
                    .containsExactly(
                        new AcceptLegalDocumentsCommand.Shown(Kind.TERMS, "v1"),
                        new AcceptLegalDocumentsCommand.Shown(Kind.PRIVACY, "p1")));
  }

  @Test
  void withoutTheCheckboxOrWithANewVersionTheDocumentsAreShownAgain() {
    var unchecked = new ExtendedModelMap();
    assertThat(controller.accept(principal, List.of("TERMS@v1"), null, unchecked))
        .isEqualTo("auth/legal-acceptance");
    assertThat((String) unchecked.get("error")).contains("marca que leíste");
    stale = true;
    var changed = new ExtendedModelMap();
    assertThat(controller.accept(principal, List.of("TERMS@v0"), "yes", changed))
        .isEqualTo("auth/legal-acceptance");
    assertThat((String) changed.get("error")).contains("cambiaron");
    assertThat(accepted).isEmpty();
  }

  @Test
  void aDocumentThatCannotBeReadIsABadRequest() {
    var model = new ExtendedModelMap();

    List<String> withoutVersion = List.of("sin-version");
    List<String> unknownKind = List.of("OTRO@v1");
    assertThatThrownBy(() -> controller.accept(principal, withoutVersion, "yes", model))
        .isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> controller.accept(principal, unknownKind, "yes", model))
        .isInstanceOf(ResponseStatusException.class);
    assertThat(controller.accept(principal, null, "yes", model)).isEqualTo("redirect:/app/home");
  }
}
