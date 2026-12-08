package com.usac.jobseeker.job.application.usecase.movesavedquestionstocompany;

import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.job.application.support.SavedQuestionsStorePort;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/**
 * Idempotente porque solo toca las que siguen sin empresa: un evento repetido (ADR-0016) no mueve
 * nada más. No aplica el máximo de la bolsa: la empresa puede pasarlo y entonces solo deja de
 * admitir nuevas hasta que se quiten algunas.
 */
public class MoveSavedQuestionsToCompanyService implements MoveSavedQuestionsToCompanyUseCase {

  private static final String USE_CASE = "move_saved_questions_to_company";

  private final SavedQuestionsStorePort saved;
  private final UseCaseMetricsPort metrics;

  public MoveSavedQuestionsToCompanyService(
      SavedQuestionsStorePort saved, UseCaseMetricsPort metrics) {
    this.saved = Objects.requireNonNull(saved, "saved");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
  }

  @Override
  @Transactional
  public void execute(MoveSavedQuestionsToCompanyCommand command) {
    int moved = saved.moveToCompany(command.account(), command.companyId());
    metrics.count(USE_CASE, moved == 0 ? "nothing" : "moved");
  }
}
