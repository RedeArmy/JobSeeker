package com.usac.jobseeker.ats.application.usecase.listcandidateapplications;

import java.util.List;

/**
 * Las postulaciones pedidas y cuántas tiene el candidato en total, para que quien pagina sepa si
 * hay otra página (`api-contract-overview.md` §8).
 *
 * @param total todas las del candidato, no solo las de esta página; en una consulta por
 *     identificador, 1 si existe y 0 si no
 */
public record CandidateApplicationsPage(List<CandidateApplication> items, long total) {

  public CandidateApplicationsPage {
    items = List.copyOf(items);
  }
}
