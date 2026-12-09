package com.usac.jobseeker.job.infrastructure.adapter.in.web;

import static com.usac.jobseeker.job.infrastructure.adapter.in.web.WebInputs.caller;
import static com.usac.jobseeker.job.infrastructure.adapter.in.web.WebInputs.postingId;

import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.support.ApplicationQuestionsView;
import com.usac.jobseeker.job.application.support.EligibilityRulesView;
import com.usac.jobseeker.job.application.support.JobPostingView;
import com.usac.jobseeker.job.application.usecase.getapplicationquestions.GetApplicationQuestionsQuery;
import com.usac.jobseeker.job.application.usecase.getapplicationquestions.GetApplicationQuestionsUseCase;
import com.usac.jobseeker.job.application.usecase.geteligibilityrules.GetEligibilityRulesQuery;
import com.usac.jobseeker.job.application.usecase.geteligibilityrules.GetEligibilityRulesUseCase;
import com.usac.jobseeker.job.application.usecase.getjobposting.GetJobPostingQuery;
import com.usac.jobseeker.job.application.usecase.getjobposting.GetJobPostingUseCase;
import com.usac.jobseeker.job.application.usecase.listjobinvitations.ListJobInvitationsQuery;
import com.usac.jobseeker.job.application.usecase.listjobinvitations.ListJobInvitationsUseCase;
import com.usac.jobseeker.job.application.usecase.listsavedquestions.ListSavedQuestionsUseCase;
import com.usac.jobseeker.job.application.usecase.listsavedquestions.SavedQuestionsView;
import com.usac.jobseeker.job.application.usecase.liststandardquestions.ListStandardQuestionsUseCase;
import com.usac.jobseeker.job.domain.model.ApplicationQuestion;
import com.usac.jobseeker.job.domain.model.ApplicationQuestions;
import com.usac.jobseeker.job.domain.model.JobPosting;
import com.usac.jobseeker.job.domain.model.ProfileField;
import com.usac.jobseeker.job.domain.model.QuestionCategory;
import com.usac.jobseeker.job.domain.model.QuestionType;
import com.usac.jobseeker.job.domain.model.SavedQuestion;
import com.usac.jobseeker.job.domain.model.StandardQuestion;
import java.security.Principal;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.springframework.stereotype.Component;
import org.springframework.ui.Model;

/**
 * La pantalla de gestión de una vacante (`/app/jobs/{id}/manage`) armada en un solo sitio: cada
 * acción que la cambia, sea de la vacante, sus reglas o sus preguntas, la vuelve a pintar entera
 * para que todos los formularios lleven la versión nueva (TDD de job §10.4 y §10.9).
 */
@Component
class ManagePage {

  static final String CONTENT_FRAGMENT = "job/manage :: content";

  private final GetJobPostingUseCase get;
  private final GetEligibilityRulesUseCase eligibility;
  private final ListJobInvitationsUseCase invitations;
  private final GetApplicationQuestionsUseCase questions;
  private final ListStandardQuestionsUseCase bank;
  private final ListSavedQuestionsUseCase saved;

  ManagePage(
      GetJobPostingUseCase get,
      GetEligibilityRulesUseCase eligibility,
      ListJobInvitationsUseCase invitations,
      GetApplicationQuestionsUseCase questions,
      ListStandardQuestionsUseCase bank,
      ListSavedQuestionsUseCase saved) {
    this.get = get;
    this.eligibility = eligibility;
    this.invitations = invitations;
    this.questions = questions;
    this.bank = bank;
    this.saved = saved;
  }

  // Gestionar es solo de quien la gestiona; para los demás la pantalla no existe (BR-JOB-01).
  JobPostingView owned(Principal principal, String id) {
    JobPostingView view = get.execute(new GetJobPostingQuery(caller(principal), postingId(id)));
    if (!view.ownedByViewer()) {
      throw new NotFoundException();
    }
    return view;
  }

  /** El contenido con un aviso de lo que se acaba de guardar. */
  String content(Principal principal, Model model, JobPostingView view, String notice) {
    fill(principal, model, view);
    model.addAttribute("notice", notice);
    return CONTENT_FRAGMENT;
  }

  void fill(Principal principal, Model model, JobPostingView view) {
    // Reglas y preguntas se leen aparte: tocan la versión de la vacante pero no son parte de su
    // vista. Se toma la vacante de la última lectura, que es la más nueva.
    EligibilityRulesView rules =
        eligibility.execute(new GetEligibilityRulesQuery(caller(principal), view.posting().id()));
    ApplicationQuestionsView asked =
        questions.execute(new GetApplicationQuestionsQuery(caller(principal), view.posting().id()));
    JobPosting p = asked.posting();
    JobManagementScreenController.options(model);
    model.addAttribute("job", JobManagementScreenController.Managed.of(p));
    model.addAttribute(
        "requirements", view.requirements().stream().map(JobLabels::requirement).toList());
    model.addAttribute(
        "rules", rules.rules().stream().map(JobManagementScreenController.RuleLine::of).toList());
    model.addAttribute(
        "invitations",
        invitations.execute(new ListJobInvitationsQuery(caller(principal), p.id())).stream()
            .map(
                i ->
                    new JobManagementScreenController.InvitationLine(
                        i.candidateProfileId(), JobLabels.day(i.invitedAt())))
            .toList());
    model.addAttribute("questions", asked.questions().stream().map(QuestionLine::of).toList());
    model.addAttribute("questionsConfigurable", asked.configurable());
    model.addAttribute("questionsFull", asked.questions().size() >= questionLimit());
    model.addAttribute("questionTypes", labelled(QuestionType.values(), JobLabels::questionType));
    model.addAttribute("profileFields", labelled(ProfileField.values(), JobLabels::fieldName));
    // Las bolsas solo se leen cuando se puede cambiar algo.
    boolean adding =
        asked.configurable()
            && p.status().isEditable()
            && asked.questions().size() < questionLimit();
    SavedQuestionsView mine = asked.configurable() ? saved.execute(caller(principal)) : null;
    model.addAttribute(
        "bank", adding ? bankGroups(caller(principal), mine) : Map.<String, List<BankOption>>of());
    model.addAttribute(
        "saved", mine == null ? List.of() : mine.questions().stream().map(SavedLine::of).toList());
    model.addAttribute("savedCompany", mine != null && mine.company());
    model.addAttribute("savedFull", mine != null && mine.full());
  }

  // BR-APPQ-12 y 10: primero las guardadas de la bolsa que se ve; después la estándar, por
  // categoría y en el orden del catálogo.
  private Map<String, List<BankOption>> bankGroups(AccountId recruiter, SavedQuestionsView mine) {
    Map<String, List<BankOption>> labelled = new LinkedHashMap<>();
    if (mine != null && !mine.questions().isEmpty()) {
      labelled.put(
          mine.company() ? "Guardadas en tu empresa" : "Tus preguntas guardadas",
          mine.questions().stream().map(BankOption::of).toList());
    }
    Map<QuestionCategory, List<BankOption>> grouped = new EnumMap<>(QuestionCategory.class);
    for (StandardQuestion q : bank.execute(recruiter)) {
      grouped.computeIfAbsent(q.content().category(), c -> new ArrayList<>()).add(BankOption.of(q));
    }
    grouped.forEach(
        (category, options) -> labelled.put(JobLabels.questionCategory(category), options));
    return labelled;
  }

  /**
   * Una pregunta de una bolsa en el selector. El valor dice de qué bolsa es (`standard:` o
   * `saved:`), para que el formulario sea uno solo.
   */
  record BankOption(String id, String label) {

    static final String STANDARD = "standard:";
    static final String SAVED = "saved:";

    static BankOption of(StandardQuestion q) {
      var c = q.content();
      String label =
          c.field() == null
              ? c.prompt()
              : c.prompt() + " — se prellena con: " + JobLabels.fieldName(c.field());
      return new BankOption(STANDARD + q.id(), label);
    }

    static BankOption of(SavedQuestion q) {
      return new BankOption(SAVED + q.id(), SavedLine.of(q).label());
    }
  }

  /** Una guardada en la lista de la bolsa, para quitarla. */
  record SavedLine(String id, String label, long version) {

    static SavedLine of(SavedQuestion q) {
      var question = q.question();
      String label =
          question.linked()
              ? question.prompt()
                  + " — se prellena con "
                  + JobLabels.profileField(question.field(), question.fieldParameter())
              : question.prompt();
      return new SavedLine(q.id().toString(), label, q.version());
    }
  }

  private static int questionLimit() {
    return ApplicationQuestions.MAX;
  }

  private static <E extends Enum<E>> Map<String, String> labelled(
      E[] values, Function<E, String> label) {
    Map<String, String> options = new LinkedHashMap<>();
    for (E value : values) {
      options.put(value.name(), label.apply(value));
    }
    return options;
  }

  /**
   * Una pregunta tal como se lista: su texto, su tipo en palabras, si es obligatoria, sus opciones
   * y, si está vinculada, el dato del perfil que la prellena (BR-APPQ-05); si se copió de una bolsa
   * (BR-APPQ-11).
   */
  record QuestionLine(
      String prompt,
      String type,
      boolean required,
      List<String> options,
      String prefilledFrom,
      boolean copied) {

    static QuestionLine of(ApplicationQuestion q) {
      return new QuestionLine(
          q.prompt(),
          JobLabels.questionType(q.type()),
          q.required(),
          q.options(),
          q.linked() ? JobLabels.profileField(q.field(), q.fieldParameter()) : null,
          q.origin() != null);
    }
  }
}
