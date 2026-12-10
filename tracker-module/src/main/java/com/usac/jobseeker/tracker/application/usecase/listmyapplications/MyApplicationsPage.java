package com.usac.jobseeker.tracker.application.usecase.listmyapplications;

import java.util.List;

/**
 * Una página de postulaciones propias con los metadatos de la convención
 * (`api-contract-overview.md` §8).
 *
 * @param totalElements todas las postulaciones del candidato, no solo las de esta página
 */
public record MyApplicationsPage(
    List<MyApplication> items, int page, int size, long totalElements) {

  public MyApplicationsPage {
    items = List.copyOf(items);
  }

  /** Hay postulaciones más antiguas que las de esta página. */
  public boolean hasNext() {
    return (long) (page + 1) * size < totalElements;
  }
}
