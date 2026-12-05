package com.usac.jobseeker.job.infrastructure.adapter.in.web;

import static com.usac.jobseeker.job.infrastructure.adapter.in.web.WebInputs.caller;
import static com.usac.jobseeker.job.infrastructure.adapter.in.web.WebInputs.postingId;
import static com.usac.jobseeker.job.infrastructure.adapter.in.web.WebInputs.required;
import static com.usac.jobseeker.job.infrastructure.adapter.in.web.WebInputs.version;

import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.InvalidStateException;
import com.usac.jobseeker.common.domain.error.InvalidTransitionException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.PublishingDeniedException;
import com.usac.jobseeker.common.domain.error.StaleStateException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.job.application.support.EligibilityRulesView;
import com.usac.jobseeker.job.application.support.JobDetailsInput;
import com.usac.jobseeker.job.application.support.JobPostingView;
import com.usac.jobseeker.job.application.usecase.createjobposting.CreateJobPostingCommand;
import com.usac.jobseeker.job.application.usecase.createjobposting.CreateJobPostingUseCase;
import com.usac.jobseeker.job.application.usecase.geteligibilityrules.GetEligibilityRulesQuery;
import com.usac.jobseeker.job.application.usecase.geteligibilityrules.GetEligibilityRulesUseCase;
import com.usac.jobseeker.job.application.usecase.getjobposting.GetJobPostingQuery;
import com.usac.jobseeker.job.application.usecase.getjobposting.GetJobPostingUseCase;
import com.usac.jobseeker.job.application.usecase.listjobinvitations.ListJobInvitationsQuery;
import com.usac.jobseeker.job.application.usecase.listjobinvitations.ListJobInvitationsUseCase;
import com.usac.jobseeker.job.application.usecase.manageeligibilityrules.ManageEligibilityRulesCommand;
import com.usac.jobseeker.job.application.usecase.manageeligibilityrules.ManageEligibilityRulesUseCase;
import com.usac.jobseeker.job.application.usecase.managejobrequirements.ManageJobRequirementsCommand;
import com.usac.jobseeker.job.application.usecase.managejobrequirements.ManageJobRequirementsUseCase;
import com.usac.jobseeker.job.application.usecase.revokeinvitation.RevokeInvitationCommand;
import com.usac.jobseeker.job.application.usecase.revokeinvitation.RevokeInvitationUseCase;
import com.usac.jobseeker.job.application.usecase.setacceptingapplications.SetAcceptingApplicationsCommand;
import com.usac.jobseeker.job.application.usecase.setacceptingapplications.SetAcceptingApplicationsUseCase;
import com.usac.jobseeker.job.application.usecase.setrecruitingstage.SetRecruitingStageCommand;
import com.usac.jobseeker.job.application.usecase.setrecruitingstage.SetRecruitingStageUseCase;
import com.usac.jobseeker.job.application.usecase.transitionjobposting.TransitionJobPostingCommand;
import com.usac.jobseeker.job.application.usecase.transitionjobposting.TransitionJobPostingUseCase;
import com.usac.jobseeker.job.application.usecase.updatejobposting.UpdateJobPostingCommand;
import com.usac.jobseeker.job.application.usecase.updatejobposting.UpdateJobPostingUseCase;
import com.usac.jobseeker.job.domain.model.EducationLevel;
import com.usac.jobseeker.job.domain.model.EligibilityRule;
import com.usac.jobseeker.job.domain.model.EligibilityRuleDraft;
import com.usac.jobseeker.job.domain.model.EligibilityRuleType;
import com.usac.jobseeker.job.domain.model.Initiator;
import com.usac.jobseeker.job.domain.model.JobPosting;
import com.usac.jobseeker.job.domain.model.JobRequirement;
import com.usac.jobseeker.job.domain.model.JobRequirementDraft;
import com.usac.jobseeker.job.domain.model.JobStatus;
import com.usac.jobseeker.job.domain.model.LanguageProficiency;
import com.usac.jobseeker.job.domain.model.RecruitingStage;
import com.usac.jobseeker.job.domain.model.RequirementType;
import com.usac.jobseeker.job.domain.model.SalaryPeriod;
import com.usac.jobseeker.job.domain.model.WorkModality;
import com.usac.jobseeker.job.domain.model.WorkSchedule;
import java.math.BigDecimal;
import java.security.Principal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindException;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * Crear y gestionar vacantes en la web (TDD de job §10.4). Son los mismos casos de uso que la API:
 * este adaptador solo arma los comandos, siempre con el reclutador de la sesión y la versión que se
 * estaba viendo.
 */
@Controller
public class JobManagementScreenController {

  private static final String BASE = "/app/jobs";
  private static final String ONE = BASE + "/{id}";
  private static final String ID = "id";
  private static final String PAGE_VIEW = "job/manage";
  private static final String CONTENT_FRAGMENT = "job/manage :: content";
  private static final String ERRORS = "job/manage :: errors";
  private static final String ERRORS_ATTRIBUTE = "errors";
  private static final String VERSION = "version";
  private static final String HX_REDIRECT = "HX-Redirect";

  private final CreateJobPostingUseCase create;
  private final UpdateJobPostingUseCase update;
  private final GetJobPostingUseCase get;
  private final ManageJobRequirementsUseCase requirements;
  private final TransitionJobPostingUseCase transitions;
  private final SetAcceptingApplicationsUseCase accepting;
  private final SetRecruitingStageUseCase stage;
  private final GetEligibilityRulesUseCase eligibility;
  private final ManageEligibilityRulesUseCase manageEligibility;
  // Las invitaciones directas se ven y se revocan desde esta pantalla (BR-ELIG-09 a 13).
  private final ListJobInvitationsUseCase invitations;
  private final RevokeInvitationUseCase revocation;

  @SuppressWarnings("java:S107") // un caso de uso por acción de la pantalla, sin fachada propia
  public JobManagementScreenController(
      CreateJobPostingUseCase create,
      UpdateJobPostingUseCase update,
      GetJobPostingUseCase get,
      ManageJobRequirementsUseCase requirements,
      TransitionJobPostingUseCase transitions,
      SetAcceptingApplicationsUseCase accepting,
      SetRecruitingStageUseCase stage,
      GetEligibilityRulesUseCase eligibility,
      ManageEligibilityRulesUseCase manageEligibility,
      ListJobInvitationsUseCase invitations,
      RevokeInvitationUseCase revokeInvitation) {
    this.create = create;
    this.update = update;
    this.get = get;
    this.requirements = requirements;
    this.transitions = transitions;
    this.accepting = accepting;
    this.stage = stage;
    this.eligibility = eligibility;
    this.manageEligibility = manageEligibility;
    this.invitations = invitations;
    this.revocation = revokeInvitation;
  }

  /** Los datos tal como llegan del formulario; un campo vacío es «sin dato». */
  record DetailsForm(
      String title,
      String description,
      WorkModality modality,
      String country,
      BigDecimal salaryMin,
      BigDecimal salaryMax,
      String salaryCurrency,
      SalaryPeriod salaryPeriod,
      Long version) {

    JobDetailsInput input() {
      // El navegador envía los saltos de línea como CRLF; se guardan igual que los de la API.
      String text = description == null ? null : description.replace("\r\n", "\n");
      return new JobDetailsInput(
          title, text, modality, country, salaryMin, salaryMax, salaryCurrency, salaryPeriod);
    }
  }

  /** Un requisito nuevo: cada tipo tiene su formulario y solo envía sus campos. */
  record RequirementForm(
      RequirementType type,
      Boolean mandatory,
      String skillName,
      Integer minLevel,
      EducationLevel educationLevel,
      Integer minYears,
      String language,
      LanguageProficiency minProficiency,
      Long version) {

    JobRequirementDraft draft() {
      return new JobRequirementDraft(
          required("type", type),
          mandatory,
          skillName,
          minLevel,
          educationLevel,
          minYears,
          language,
          minProficiency);
    }
  }

  /** Una regla de elegibilidad nueva: cada tipo tiene su formulario y solo envía sus campos. */
  record RuleForm(
      EligibilityRuleType type,
      Boolean hideIfNotEligible,
      String countries,
      String country,
      EducationLevel minLevel,
      Integer minYears,
      List<WorkModality> modalities,
      WorkSchedule schedule,
      String language,
      LanguageProficiency minProficiency,
      BigDecimal maxAmount,
      String currency,
      SalaryPeriod period,
      Long version) {

    EligibilityRuleDraft draft() {
      // Los países se escriben separados por comas; el dominio valida cada código.
      List<String> codes =
          countries == null || countries.isBlank()
              ? null
              : java.util.Arrays.stream(countries.split(","))
                  .map(String::trim)
                  .filter(c -> !c.isEmpty())
                  .map(c -> c.toUpperCase(Locale.ROOT))
                  .toList();
      return new EligibilityRuleDraft(
          required("type", type),
          hideIfNotEligible,
          true,
          codes,
          blankToNull(country),
          minLevel,
          minYears,
          modalities == null || modalities.isEmpty() ? null : modalities,
          schedule,
          language == null || language.isBlank() ? null : language.trim().toLowerCase(Locale.ROOT),
          minProficiency,
          maxAmount,
          blankToNull(currency),
          period);
    }

    private static String blankToNull(String raw) {
      return raw == null || raw.isBlank() ? null : raw.trim().toUpperCase(Locale.ROOT);
    }
  }

  @PostMapping(BASE)
  ResponseEntity<Void> createPosting(Principal principal, @ModelAttribute DetailsForm form) {
    JobPostingView view =
        create.execute(new CreateJobPostingCommand(caller(principal), form.input()));
    return redirect(BASE + "/" + view.posting().id().value() + "/manage");
  }

  @GetMapping(ONE + "/manage")
  String manage(Principal principal, @PathVariable(ID) String id, Model model) {
    fill(principal, model, owned(principal, id));
    return PAGE_VIEW;
  }

  @PutMapping(ONE + "/details")
  String saveDetails(
      Principal principal,
      @PathVariable(ID) String id,
      @ModelAttribute DetailsForm form,
      Model model) {
    return content(
        principal,
        model,
        update.execute(
            new UpdateJobPostingCommand(
                caller(principal), postingId(id), version(form.version()), form.input())),
        "Datos guardados.");
  }

  @PostMapping(ONE + "/requirements")
  String addRequirement(
      Principal principal,
      @PathVariable(ID) String id,
      @ModelAttribute RequirementForm form,
      Model model) {
    JobRequirementDraft added = form.draft();
    return replace(
        principal,
        id,
        version(form.version()),
        current -> {
          List<JobRequirementDraft> wanted = drafts(current);
          wanted.add(added);
          return wanted;
        },
        model);
  }

  @DeleteMapping(ONE + "/requirements/{position}")
  String removeRequirement(
      Principal principal,
      @PathVariable(ID) String id,
      @PathVariable("position") int position,
      @RequestParam(name = VERSION, required = false) Long expected,
      Model model) {
    return replace(
        principal,
        id,
        version(expected),
        current -> {
          List<JobRequirementDraft> wanted = drafts(current);
          if (position < 0 || position >= wanted.size()) {
            throw new StaleStateException();
          }
          wanted.remove(position);
          return wanted;
        },
        model);
  }

  @PostMapping(ONE + "/eligibility-rules")
  String addRule(
      Principal principal,
      @PathVariable(ID) String id,
      @ModelAttribute RuleForm form,
      Model model) {
    EligibilityRuleDraft added = form.draft();
    return replaceRules(
        principal,
        id,
        version(form.version()),
        current -> {
          current.add(added);
          return current;
        },
        model);
  }

  @DeleteMapping(ONE + "/eligibility-rules/{position}")
  String removeRule(
      Principal principal,
      @PathVariable(ID) String id,
      @PathVariable("position") int position,
      @RequestParam(name = VERSION, required = false) Long expected,
      Model model) {
    return replaceRules(
        principal,
        id,
        version(expected),
        current -> {
          checkPosition(current, position);
          current.remove(position);
          return current;
        },
        model);
  }

  // BR-ELIG-05: desactivar la deja guardada sin evaluarla; reactivarla la vuelve a aplicar.
  @PutMapping(ONE + "/eligibility-rules/{position}/active")
  String toggleRule(
      Principal principal,
      @PathVariable(ID) String id,
      @PathVariable("position") int position,
      @RequestParam(name = "active") boolean active,
      @RequestParam(name = VERSION, required = false) Long expected,
      Model model) {
    return replaceRules(
        principal,
        id,
        version(expected),
        current -> {
          checkPosition(current, position);
          EligibilityRuleDraft r = current.get(position);
          current.set(
              position,
              new EligibilityRuleDraft(
                  r.type(),
                  r.hideIfNotEligible(),
                  active,
                  r.countries(),
                  r.country(),
                  r.minLevel(),
                  r.minYears(),
                  r.modalities(),
                  r.schedule(),
                  r.language(),
                  r.minProficiency(),
                  r.maxAmount(),
                  r.currency(),
                  r.period()));
          return current;
        },
        model);
  }

  // BR-ELIG-13: revocar no retira la postulación ya enviada; solo vuelve a aplicar las reglas.
  @DeleteMapping(ONE + "/invitations/{profileId}")
  String revokeInvitation(
      Principal principal,
      @PathVariable(ID) String id,
      @PathVariable("profileId") String profileId,
      Model model) {
    revocation.execute(
        new RevokeInvitationCommand(
            caller(principal), postingId(id), postingId(profileId).value()));
    return content(principal, model, owned(principal, id), "Invitación revocada.");
  }

  @PostMapping(ONE + "/transitions")
  String transition(
      Principal principal,
      @PathVariable(ID) String id,
      @RequestParam(name = "to", required = false) JobStatus to,
      @RequestParam(name = VERSION, required = false) Long expected,
      Model model) {
    JobPostingView view = move(principal, id, required("to", to), version(expected));
    return content(
        principal,
        model,
        view,
        "La vacante quedó "
            + JobLabels.status(view.posting().status()).toLowerCase(Locale.ROOT)
            + ".");
  }

  @DeleteMapping(ONE)
  ResponseEntity<Void> delete(
      Principal principal,
      @PathVariable(ID) String id,
      @RequestParam(name = VERSION, required = false) Long expected) {
    move(principal, id, JobStatus.DELETED, version(expected));
    return redirect(BASE + "/mine");
  }

  @PutMapping(ONE + "/accepting")
  String setAccepting(
      Principal principal,
      @PathVariable(ID) String id,
      @RequestParam(name = "accepting") boolean open,
      @RequestParam(name = VERSION, required = false) Long expected,
      Model model) {
    return content(
        principal,
        model,
        accepting.execute(
            new SetAcceptingApplicationsCommand(
                caller(principal), postingId(id), open, version(expected))),
        open ? "Vuelve a recibir postulaciones." : "Dejó de recibir postulaciones.");
  }

  @PutMapping(ONE + "/stage")
  String setStage(
      Principal principal,
      @PathVariable(ID) String id,
      @RequestParam(name = "stage", required = false) RecruitingStage wanted,
      @RequestParam(name = VERSION, required = false) Long expected,
      Model model) {
    return content(
        principal,
        model,
        stage.execute(
            new SetRecruitingStageCommand(
                caller(principal), postingId(id), required("stage", wanted), version(expected))),
        "Etapa actualizada.");
  }

  // ---- rechazos: solo se reemplaza la zona de avisos, para no perder lo escrito ----

  @ExceptionHandler(ValidationFailedException.class)
  @ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT)
  String invalid(ValidationFailedException failure, Model model) {
    return rejected(model, JobMessages.describe(failure.violations()));
  }

  /** Un número o una opción que no se puede leer. */
  @ExceptionHandler(BindException.class)
  @ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT)
  String unreadable(Model model) {
    return rejected(model, List.of("Revisa los valores del formulario."));
  }

  @ExceptionHandler(PublishingDeniedException.class)
  @ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT)
  String publishingDenied(PublishingDeniedException denied, Model model) {
    return rejected(model, List.of(JobMessages.denied(denied.reason())));
  }

  @ExceptionHandler({InvalidTransitionException.class, InvalidStateException.class})
  @ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT)
  String notAllowedNow(Model model) {
    return rejected(model, List.of("El estado actual de la vacante no permite esa acción."));
  }

  @ExceptionHandler(StaleStateException.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  String stale(Model model) {
    return rejected(
        model,
        List.of("La vacante cambió desde que la abriste. Recarga la página y repite tu cambio."));
  }

  @ExceptionHandler(NotFoundException.class)
  @ResponseStatus(HttpStatus.NOT_FOUND)
  String notFound() {
    return "job/not-found";
  }

  @ExceptionHandler(ForbiddenCapabilityException.class)
  @ResponseStatus(HttpStatus.FORBIDDEN)
  String forbidden() {
    return "job/forbidden";
  }

  // ---- auxiliares ----

  // Gestionar es solo de quien la gestiona; para los demás la pantalla no existe (BR-JOB-01).
  private JobPostingView owned(Principal principal, String id) {
    JobPostingView view = get.execute(new GetJobPostingQuery(caller(principal), postingId(id)));
    if (!view.ownedByViewer()) {
      throw new NotFoundException();
    }
    return view;
  }

  // El caso de uso reemplaza la lista entera: se arma sobre la guardada y viaja con la versión que
  // se veía, así que si cambió entre medias se rechaza en vez de pisarla.
  private String replace(
      Principal principal,
      String id,
      long expected,
      Function<List<JobRequirement>, List<JobRequirementDraft>> change,
      Model model) {
    JobPostingView current = owned(principal, id);
    if (current.posting().version() != expected) {
      throw new StaleStateException();
    }
    JobPostingView saved =
        requirements.execute(
            new ManageJobRequirementsCommand(
                caller(principal), postingId(id), expected, change.apply(current.requirements())));
    return content(principal, model, saved, "Requisitos actualizados.");
  }

  // Igual que los requisitos: la lista entera se arma sobre la guardada, con la versión vista.
  private String replaceRules(
      Principal principal,
      String id,
      long expected,
      java.util.function.UnaryOperator<List<EligibilityRuleDraft>> change,
      Model model) {
    EligibilityRulesView current =
        eligibility.execute(new GetEligibilityRulesQuery(caller(principal), postingId(id)));
    if (current.posting().version() != expected) {
      throw new StaleStateException();
    }
    List<EligibilityRuleDraft> wanted = new ArrayList<>();
    current.rules().forEach(r -> wanted.add(EligibilityRulesContract.Rule.from(r).draft()));
    manageEligibility.execute(
        new ManageEligibilityRulesCommand(
            caller(principal), postingId(id), expected, change.apply(wanted)));
    return content(principal, model, owned(principal, id), "Reglas de elegibilidad actualizadas.");
  }

  private static void checkPosition(List<?> current, int position) {
    if (position < 0 || position >= current.size()) {
      throw new StaleStateException();
    }
  }

  private static List<JobRequirementDraft> drafts(List<JobRequirement> stored) {
    List<JobRequirementDraft> drafts = new ArrayList<>();
    for (JobRequirement r : stored) {
      drafts.add(
          new JobRequirementDraft(
              r.type(),
              r.mandatory(),
              r.skillName(),
              r.minLevel(),
              r.educationLevel(),
              r.minYears(),
              r.language(),
              r.minProficiency()));
    }
    return drafts;
  }

  private JobPostingView move(Principal principal, String id, JobStatus to, long expected) {
    return transitions.execute(
        new TransitionJobPostingCommand(caller(principal), postingId(id), to, expected));
  }

  private static ResponseEntity<Void> redirect(String path) {
    return ResponseEntity.noContent().header(HX_REDIRECT, path).build();
  }

  private static String rejected(Model model, List<String> messages) {
    model.addAttribute(ERRORS_ATTRIBUTE, messages);
    return ERRORS;
  }

  private String content(Principal principal, Model model, JobPostingView view, String notice) {
    fill(principal, model, view);
    model.addAttribute("notice", notice);
    return CONTENT_FRAGMENT;
  }

  private void fill(Principal principal, Model model, JobPostingView view) {
    // Las reglas se leen aparte: tocan la versión de la vacante pero no son parte de su vista.
    EligibilityRulesView rules =
        eligibility.execute(new GetEligibilityRulesQuery(caller(principal), view.posting().id()));
    JobPosting p = rules.posting();
    options(model);
    model.addAttribute("job", Managed.of(p));
    model.addAttribute(
        "requirements", view.requirements().stream().map(JobLabels::requirement).toList());
    model.addAttribute("rules", rules.rules().stream().map(RuleLine::of).toList());
    model.addAttribute(
        "invitations",
        invitations.execute(new ListJobInvitationsQuery(caller(principal), p.id())).stream()
            .map(i -> new InvitationLine(i.candidateProfileId(), JobLabels.day(i.invitedAt())))
            .toList());
  }

  /** Las opciones de los desplegables, comunes al alta y a la gestión. */
  static void options(Model model) {
    model.addAttribute("modalities", labelled(WorkModality.values(), JobLabels::modality));
    model.addAttribute(
        "periods",
        labelled(SalaryPeriod.values(), p -> p == SalaryPeriod.MONTH ? "Mensual" : "Anual"));
    model.addAttribute("educationLevels", labelled(EducationLevel.values(), JobLabels::education));
    model.addAttribute("proficiencies", labelled(LanguageProficiency.values(), Enum::name));
    model.addAttribute("schedules", labelled(WorkSchedule.values(), JobLabels::schedule));
  }

  /** Una invitación vigente: el perfil opaco, como en la lista de sugeridos, y su fecha. */
  record InvitationLine(UUID profileId, String invitedOn) {}

  /** Una regla guardada tal como se lista: su texto y si está activa y oculta la vacante. */
  record RuleLine(String text, boolean active, boolean hides) {

    static RuleLine of(EligibilityRule rule) {
      return new RuleLine(JobLabels.rule(rule), rule.active(), rule.hideIfNotEligible());
    }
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
   * Lo que la pantalla de gestión pinta: los valores crudos del formulario y qué se puede hacer.
   */
  record Managed(
      UUID id,
      long version,
      String title,
      String description,
      String modality,
      String country,
      BigDecimal salaryMin,
      BigDecimal salaryMax,
      String salaryCurrency,
      String salaryPeriod,
      String status,
      boolean editable,
      boolean published,
      boolean accepting,
      boolean reviewing,
      boolean canPublish,
      boolean canReopen,
      boolean canClose,
      boolean canDelete) {

    static Managed of(JobPosting p) {
      var details = p.details();
      var salary = details.salary();
      JobStatus status = p.status();
      // Los botones salen de la máquina de estados, no de una lista aparte.
      boolean toPublished = status.canMoveTo(JobStatus.PUBLISHED, Initiator.OWNER);
      return new Managed(
          p.id().value(),
          p.version(),
          details.title(),
          details.description(),
          details.modality() == null ? null : details.modality().name(),
          details.country(),
          salary == null ? null : salary.min(),
          salary == null ? null : salary.max(),
          salary == null ? null : salary.currency(),
          salary == null ? null : salary.period().name(),
          JobLabels.status(status),
          status.isEditable(),
          status == JobStatus.PUBLISHED,
          p.acceptingApplications(),
          p.recruitingStage() == RecruitingStage.REVIEWING,
          toPublished && status == JobStatus.DRAFT,
          toPublished && status == JobStatus.CLOSED,
          status.canMoveTo(JobStatus.CLOSED, Initiator.OWNER),
          status.canMoveTo(JobStatus.DELETED, Initiator.OWNER));
    }
  }
}
