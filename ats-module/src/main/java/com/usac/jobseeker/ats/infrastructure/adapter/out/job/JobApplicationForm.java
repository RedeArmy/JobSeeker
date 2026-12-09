package com.usac.jobseeker.ats.infrastructure.adapter.out.job;

import com.usac.jobseeker.ats.application.usecase.submitapplication.ApplicationFormPort;
import com.usac.jobseeker.ats.domain.model.FormQuestion;
import com.usac.jobseeker.ats.domain.model.QuestionType;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.usecase.prefillapplicationform.ApplicationForm;
import com.usac.jobseeker.job.application.usecase.prefillapplicationform.PrefillApplicationFormQuery;
import com.usac.jobseeker.job.application.usecase.prefillapplicationform.PrefillApplicationFormUseCase;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Pide a `job` el formulario con su caso de uso público (ARCH-04). Los tipos viajan como nombres
 * estables y los de `job` coinciden con los de `ats` mientras la carga de archivo no exista.
 */
@Component
public class JobApplicationForm implements ApplicationFormPort {

  private final PrefillApplicationFormUseCase prefill;

  public JobApplicationForm(PrefillApplicationFormUseCase prefill) {
    this.prefill = prefill;
  }

  @Override
  public Form formFor(AccountId candidate, UUID jobPostingId) {
    ApplicationForm form =
        prefill.execute(new PrefillApplicationFormQuery(candidate, jobPostingId));
    return new Form(
        form.fingerprint(),
        form.questions().stream()
            .map(
                q ->
                    new FormQuestion(
                        q.position(),
                        QuestionType.valueOf(q.type()),
                        q.prompt(),
                        q.required(),
                        q.options(),
                        q.field(),
                        q.fieldParameter(),
                        q.prefilled()))
            .toList());
  }
}
