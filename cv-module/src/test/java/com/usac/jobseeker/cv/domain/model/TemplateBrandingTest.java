package com.usac.jobseeker.cv.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** BR-CVGEN-01: lo que una plantilla cambia, con colores que solo pueden ser `#rrggbb`. */
class TemplateBrandingTest {

  private static List<FieldViolation> violations(
      String name, String display, String primary, String secondary, String footer) {
    return org.junit.jupiter.api.Assertions.assertThrows(
            ValidationFailedException.class,
            () -> TemplateBranding.of(name, display, primary, secondary, footer))
        .violations();
  }

  @Test
  void blankColorsFallBackToTheDefaultsAndValidOnesAreLowercased() {
    var plain = TemplateBranding.of("Mi agencia", null, " ", null, null);
    var custom = TemplateBranding.of("Mi agencia", "Acme", "#AABBCC", "#112233", "Pie");

    assertThat(plain.primaryColor()).isEqualTo(TemplateBranding.DEFAULT_PRIMARY);
    assertThat(plain.secondaryColor()).isEqualTo(TemplateBranding.DEFAULT_SECONDARY);
    assertThat(custom.primaryColor()).isEqualTo("#aabbcc");
    assertThat(custom.displayName()).isEqualTo("Acme");
  }

  // Lo único que llega a la hoja de estilos es un `#rrggbb`: nada de CSS arbitrario.
  @Test
  void aColorThatIsNotAHexTripletIsRejected() {
    for (String bad :
        List.of("red", "#abc", "#gggggg", "#aabbcc;x", "url(http://x)", "#aabbccdd")) {
      assertThat(violations("N", null, bad, null, null))
          .extracting(FieldViolation::field, FieldViolation::code)
          .containsExactly(org.assertj.core.groups.Tuple.tuple("primaryColor", "INVALID"));
    }
  }

  @Test
  void theNameIsRequiredAndEveryTextIsBounded() {
    assertThat(violations(null, null, null, null, null))
        .extracting(FieldViolation::field)
        .containsExactly("name");
    assertThat(
            violations("n".repeat(81), "d".repeat(121), null, null, "f".repeat(201)).stream()
                .map(FieldViolation::field))
        .containsExactlyInAnyOrder("name", "displayName", "footer");
  }

  @Test
  void aTemplateStartsAtVersionOneCarriesItsLogoAndNeverPrintsIt() {
    var owner = new AccountId(UUID.randomUUID());
    var now = Instant.parse("2026-12-11T10:00:00Z");
    var template =
        RecruiterTemplate.create(
            UUID.randomUUID(), owner, TemplateBranding.of("N", null, null, null, null), now);

    var edited =
        template.edit(TemplateBranding.of("Otro", null, null, null, null), now.plusSeconds(1));
    var withLogo =
        new RecruiterTemplate(
            template.id(), owner, template.branding(), new byte[] {1, 2}, "image/png", 1, now, now);

    assertThat(template.version()).isEqualTo(1);
    assertThat(edited.version()).isEqualTo(2);
    assertThat(template.hasLogo()).isFalse();
    assertThat(withLogo.hasLogo()).isTrue();
    assertThat(withLogo.logo()).isNotSameAs(withLogo.logo()).containsExactly(1, 2);
    assertThat(withLogo.toString()).doesNotContain("N", "1, 2");
    var sameAgain =
        new RecruiterTemplate(
            template.id(), owner, template.branding(), new byte[] {1, 2}, "image/png", 1, now, now);
    assertThat(withLogo).isEqualTo(sameAgain).isNotEqualTo(template).hasSameHashCodeAs(sameAgain);
    var input3 = template.id();
    var input4 = template.branding();
    assertThatThrownBy(
            () -> new RecruiterTemplate(input3, owner, input4, new byte[] {1}, null, 1, now, now))
        .isInstanceOf(IllegalArgumentException.class);
    var input1 = template.id();
    var input2 = template.branding();
    assertThatThrownBy(() -> new RecruiterTemplate(input1, owner, input2, null, null, 0, now, now))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
