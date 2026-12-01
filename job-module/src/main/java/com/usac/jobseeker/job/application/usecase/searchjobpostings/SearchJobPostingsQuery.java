package com.usac.jobseeker.job.application.usecase.searchjobpostings;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.domain.model.SalaryPeriod;
import com.usac.jobseeker.job.domain.model.WorkModality;
import java.math.BigDecimal;
import java.util.Objects;

/**
 * Lo que un candidato busca (ADR-0023). Todo es opcional salvo quién pregunta; sin texto ni filtros
 * es el listado general.
 *
 * @param salaryMin se compara solo con salarios en la misma moneda y periodo (BR-MATCH-10)
 */
public record SearchJobPostingsQuery(
    AccountId viewer,
    String text,
    WorkModality modality,
    String country,
    BigDecimal salaryMin,
    String salaryCurrency,
    SalaryPeriod salaryPeriod,
    boolean onlyOpen,
    int page,
    int size) {

  public static final int MAX_SIZE = 50;
  public static final int MAX_PAGE = 10_000;
  public static final int MAX_TEXT = 200;

  public SearchJobPostingsQuery {
    Objects.requireNonNull(viewer, "viewer");
  }

  public long offset() {
    return (long) page * size;
  }
}
