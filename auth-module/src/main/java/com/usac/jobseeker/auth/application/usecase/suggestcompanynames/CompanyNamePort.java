package com.usac.jobseeker.auth.application.usecase.suggestcompanynames;

import java.util.List;

/** Búsqueda por nombre entre las empresas registradas. */
public interface CompanyNamePort {

  /** Las que contienen el texto, sin distinguir mayúsculas, ordenadas por nombre. */
  List<String> containing(String text, int limit);
}
