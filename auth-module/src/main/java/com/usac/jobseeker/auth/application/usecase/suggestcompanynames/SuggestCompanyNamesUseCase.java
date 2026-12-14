package com.usac.jobseeker.auth.application.usecase.suggestcompanynames;

import java.util.List;

/**
 * Las empresas registradas cuyo nombre contiene lo que la persona escribe al declarar un empleo
 * (ADR-0035 D4). Solo nombres de empresas que un operador aprobó; pocas y con un mínimo de letras.
 */
public interface SuggestCompanyNamesUseCase {

  List<String> execute(String typed);
}
