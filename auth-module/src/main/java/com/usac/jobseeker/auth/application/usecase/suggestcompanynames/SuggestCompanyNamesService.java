package com.usac.jobseeker.auth.application.usecase.suggestcompanynames;

import java.util.List;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/** Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). */
public class SuggestCompanyNamesService implements SuggestCompanyNamesUseCase {

  static final int MIN_LENGTH = 2;
  static final int MAX_LENGTH = 120;
  static final int LIMIT = 10;

  private final CompanyNamePort companies;

  public SuggestCompanyNamesService(CompanyNamePort companies) {
    this.companies = Objects.requireNonNull(companies, "companies");
  }

  @Override
  @Transactional(readOnly = true)
  public List<String> execute(String typed) {
    String text = typed == null ? "" : typed.strip();
    return text.length() < MIN_LENGTH || text.length() > MAX_LENGTH
        ? List.of()
        : companies.containing(text, LIMIT);
  }
}
