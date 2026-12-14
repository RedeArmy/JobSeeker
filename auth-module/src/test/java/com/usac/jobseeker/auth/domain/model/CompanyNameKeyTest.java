package com.usac.jobseeker.auth.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CompanyNameKeyTest {

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      value = {
        "Banco Industrial, S.A.|banco industrial",
        "BANCO  INDUSTRIAL|banco industrial",
        "Telefónica de Guatemala Ltda.|telefonica de guatemala",
        "Café Ñandú S.A.S.|cafe nandu",
        "Acme Corporation Inc|acme",
        "Sociedad Minera S. A.|sociedad minera",
        "Sociedad Anónima|sociedad anonima",
        "S.A.|s a",
        "  Acme!!  |acme"
      })
  void theKeyIgnoresCaseAccentsPunctuationAndTrailingLegalForms(String name, String key) {
    assertThat(CompanyNameKey.of(name)).isEqualTo(key);
  }

  @Test
  void legalWordsInTheMiddleOfTheNameAreKept() {
    assertThat(CompanyNameKey.of("Compañía Ltda Norte")).isEqualTo("compania ltda norte");
  }

  @Test
  void partialNamesAreNotTheSameName() {
    assertThat(CompanyNameKey.of("Banco")).isNotEqualTo(CompanyNameKey.of("Banco Industrial"));
  }

  @Test
  void aBlankTooShortOrTooLongNameIsRejected() {
    assertThatThrownBy(() -> CompanyNameKey.of(null)).isInstanceOf(ValidationFailedException.class);
    assertThatThrownBy(() -> CompanyNameKey.of("  ")).isInstanceOf(ValidationFailedException.class);
    assertThatThrownBy(() -> CompanyNameKey.of("a")).isInstanceOf(ValidationFailedException.class);
    assertThatThrownBy(() -> CompanyNameKey.of("!!!"))
        .isInstanceOf(ValidationFailedException.class);
    String tooLong = "x".repeat(121);
    assertThatThrownBy(() -> CompanyNameKey.of(tooLong))
        .isInstanceOf(ValidationFailedException.class);
  }
}
