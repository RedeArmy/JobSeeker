package com.usac.jobseeker.common.application.mail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Un correo no puede llevar saltos de línea en lo que va a las cabeceras (ADR-0022). */
class EmailMessageTest {

  @Test
  void aWellFormedMessageKeepsItsFieldsAndItsHeadersAreCopied() {
    var headers = new java.util.HashMap<>(Map.of("List-Unsubscribe", "<https://x>"));
    var message = new EmailMessage("ana@example.test", "Asunto", "Cuerpo", headers);
    headers.put("Bcc", "otro");

    assertThat(message.to()).isEqualTo("ana@example.test");
    assertThat(message.headers()).containsOnlyKeys("List-Unsubscribe");
  }

  @ParameterizedTest
  @ValueSource(strings = {"a@b.test\nBcc: x@y.test", "a@b.test\r", " "})
  void aRecipientWithLineBreaksOrBlankIsRejected(String to) {
    assertThatThrownBy(() -> new EmailMessage(to, "Asunto", "Cuerpo", Map.of()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @ParameterizedTest
  @ValueSource(strings = {"Hola\r\nBcc: x@y.test", "Hola\n", ""})
  void aSubjectWithLineBreaksOrBlankIsRejected(String subject) {
    assertThatThrownBy(() -> new EmailMessage("a@b.test", subject, "Cuerpo", Map.of()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void aHeaderNameOrValueWithLineBreaksIsRejected() {
    assertThatThrownBy(
            () -> new EmailMessage("a@b.test", "Asunto", "Cuerpo", Map.of("X-A", "v\r\nBcc: x")))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new EmailMessage("a@b.test", "Asunto", "Cuerpo", Map.of("X-A\n", "v")))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void theFieldsAreRequiredAndTheTextNeverShowsTheRecipientOrTheBody() {
    assertThatThrownBy(() -> new EmailMessage(null, "a", "b", Map.of())).hasMessageContaining("to");
    assertThatThrownBy(() -> new EmailMessage("a@b.test", null, "b", Map.of()))
        .hasMessageContaining("subject");
    assertThatThrownBy(() -> new EmailMessage("a@b.test", "a", null, Map.of()))
        .hasMessageContaining("body");
    assertThatThrownBy(() -> new EmailMessage("a@b.test", "a", "b", null))
        .hasMessageContaining("headers");

    var message = new EmailMessage("secreto@example.test", "Asunto", "Cuerpo privado", Map.of());
    assertThat(message.toString()).contains("Asunto").doesNotContain("secreto", "privado");
  }

  @Test
  void withoutAProviderTheNoneSenderIsUnavailableAndRefusesToSend() {
    assertThat(EmailSenderPort.NONE.isAvailable()).isFalse();
    assertThatThrownBy(
            () ->
                EmailSenderPort.NONE.send(
                    new EmailMessage("a@b.test", "Asunto", "Cuerpo", Map.of())))
        .isInstanceOf(EmailDeliveryException.class);
  }
}
