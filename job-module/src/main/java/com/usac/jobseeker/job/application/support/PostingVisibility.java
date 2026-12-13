package com.usac.jobseeker.job.application.support;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import java.util.Objects;

/**
 * Si el descubrimiento oculta una vacante concreta a un candidato (ADR-0035 §3): lo mismo que el
 * listado, para el detalle, la postulación y su formulario. Para él no existe.
 */
public class PostingVisibility {

  private final JobPostingStorePort postings;
  private final HiddenPostingsPort hidden;

  public PostingVisibility(JobPostingStorePort postings, HiddenPostingsPort hidden) {
    this.postings = Objects.requireNonNull(postings, "postings");
    this.hidden = Objects.requireNonNull(hidden, "hidden");
  }

  public boolean isHidden(JobPostingId posting, AccountId candidate) {
    HiddenPostings from = hidden.of(candidate);
    // Lo habitual es que no haya nada que ocultar: no se paga la consulta.
    return !from.equals(HiddenPostings.NONE) && postings.isHidden(posting, from);
  }
}
