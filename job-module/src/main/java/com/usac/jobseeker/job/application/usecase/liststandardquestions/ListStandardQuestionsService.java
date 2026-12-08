package com.usac.jobseeker.job.application.usecase.liststandardquestions;

import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.support.JobChange;
import com.usac.jobseeker.job.application.support.StandardQuestionsStorePort;
import com.usac.jobseeker.job.domain.model.StandardQuestion;
import java.util.List;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/**
 * Solo las activas: una retirada deja de ofrecerse, pero las vacantes que ya la copiaron la
 * conservan (BR-APPQ-11). No depende de la bandera: leer la bolsa no cambia ninguna vacante.
 */
public class ListStandardQuestionsService implements ListStandardQuestionsUseCase {

  private static final String USE_CASE = "list_standard_questions";

  private final StandardQuestionsStorePort store;
  private final JobChange change;
  private final UseCaseMetricsPort metrics;

  public ListStandardQuestionsService(
      StandardQuestionsStorePort store, JobChange change, UseCaseMetricsPort metrics) {
    this.store = Objects.requireNonNull(store, "store");
    this.change = Objects.requireNonNull(change, "change");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
  }

  @Override
  @Transactional(readOnly = true)
  public List<StandardQuestion> execute(AccountId recruiter) {
    change.requireRecruiter(USE_CASE, recruiter);
    List<StandardQuestion> found = store.findActive();
    metrics.count(USE_CASE, "listed");
    return found;
  }
}
