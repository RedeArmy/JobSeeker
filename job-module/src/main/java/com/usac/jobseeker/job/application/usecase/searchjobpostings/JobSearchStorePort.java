package com.usac.jobseeker.job.application.usecase.searchjobpostings;

import com.usac.jobseeker.job.application.support.HiddenPostings;
import com.usac.jobseeker.job.domain.model.CandidateFacts;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import java.util.List;
import java.util.UUID;

/** La consulta de búsqueda: visibilidad, filtros, texto y fusión de las dos listas, en la base. */
public interface JobSearchStorePort {

  /** Una página de identificadores, ya en orden, y el total de resultados. */
  record Hits(List<JobPostingId> ids, long total) {
    public Hits {
      ids = List.copyOf(ids);
    }
  }

  /**
   * @param criteria ya validada y normalizada
   * @param semantic vecinos por significado, en orden; vacío si no hay
   * @param facts los datos del perfil de quien busca, para ocultar lo que una regla le oculta
   *     (BR-ELIG-04)
   * @param hidden de quién no ve vacantes (ADR-0035)
   */
  Hits search(
      SearchJobPostingsQuery criteria,
      List<UUID> semantic,
      CandidateFacts facts,
      HiddenPostings hidden);
}
