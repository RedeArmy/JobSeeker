package com.usac.jobseeker.app.infrastructure.adapter.in.web;

import static com.usac.jobseeker.app.infrastructure.security.AccountDeletionNotice.DELETION_CANCELLED;

import com.usac.jobseeker.app.infrastructure.security.ClavarisProperties;
import com.usac.jobseeker.app.infrastructure.security.CurrentActor;
import com.usac.jobseeker.auth.application.usecase.getsurveystate.GetSurveyStateQuery;
import com.usac.jobseeker.auth.application.usecase.getsurveystate.GetSurveyStateUseCase;
import com.usac.jobseeker.auth.application.usecase.getsurveystate.SurveyState;
import com.usac.jobseeker.auth.application.usecase.listmynotices.ListMyNoticesUseCase;
import com.usac.jobseeker.common.application.features.FeatureFlags;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.application.security.OperatorPolicyPort;
import com.usac.jobseeker.common.domain.model.Actor;
import com.usac.jobseeker.common.domain.model.Capability;
import com.usac.jobseeker.cv.application.usecase.decideexperienceproposal.DecideExperienceProposalUseCase;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.util.Map;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;

/**
 * Portada pública, desde donde se crea la cuenta o se inicia sesión, e inicio protegido, que
 * confirma quién ha entrado y con qué capacidades (BR-ACCT-01).
 */
@Controller
class HomeController {

  // Los textos de los avisos (BR-ACCT-16); `auth` solo guarda el código.
  private static final Map<String, String> NOTICE_TEXTS =
      Map.ofEntries(
          Map.entry(
              "MEMBERSHIP_APPROVED",
              "Tu pertenencia a la empresa fue aprobada. Configura tu respaldo."),
          Map.entry(
              "MEMBERSHIP_REJECTED", "Tu solicitud de pertenencia a la empresa fue rechazada."),
          Map.entry("REMOVED_FROM_COMPANY", "Un operador te retiró de la empresa."),
          Map.entry("BACKUP_REQUESTED", "Un colega te pide ser su reclutador de respaldo."),
          Map.entry("BACKUP_ACCEPTED", "Tu reclutador de respaldo aceptó."),
          Map.entry(
              "BACKUP_REMOVED", "Te quedaste sin reclutador de respaldo: configura uno nuevo."),
          Map.entry(
              "POSTINGS_RECEIVED",
              "Recibiste vacantes como respaldo. Revísalas en «Mis vacantes»."),
          Map.entry(
              "POSTINGS_RETURNED", "Recuperaste las vacantes que habían pasado a tu respaldo."),
          Map.entry(
              "POSTINGS_CLOSED",
              "Las vacantes publicadas de la empresa que dejaste se cerraron: no había respaldo."),
          Map.entry(
              "RECONTACT_INVITATION",
              "Tienes una invitación para un proceso nuevo. Revísala en «Invitaciones»."),
          Map.entry(
              "INVITATION_ACCEPTED",
              "Un candidato aceptó tu invitación: ya está en el pipeline de la vacante."),
          Map.entry(
              "CONTACT_REQUEST",
              "Un reclutador te invita a postular a una de sus vacantes. Revísala en «Invitaciones»."),
          Map.entry(
              "ELIGIBILITY_INVITATION",
              "Un reclutador te invita a postular a una vacante aunque no cumplas todos sus"
                  + " requisitos. Revísala en «Invitaciones»."),
          Map.entry(
              "APPLICATION_UPDATED",
              "Hay novedades en una de tus postulaciones. Revísala en «Mis postulaciones»."),
          Map.entry(
              "FOLLOW_UP_REQUEST",
              "Un reclutador te pide información adicional sobre una de tus postulaciones."
                  + " Respóndela en «Mis postulaciones»; no responder no detiene tu proceso."),
          Map.entry(
              "FOLLOW_UP_ANSWERED",
              "Un candidato respondió tu solicitud de información. Revísala en el detalle de su"
                  + " postulación."),
          Map.entry(
              "SAVED_SEARCH_DIGEST",
              "Hay vacantes nuevas que coinciden con una de tus búsquedas guardadas. Revísalas en"
                  + " «Mis búsquedas»."),
          Map.entry(
              "SCHEDULED_TRANSITION_SKIPPED",
              "Una transición que programaste en una de tus vacantes no se ejecutó porque ya no"
                  + " aplicaba. Revisa el estado de la vacante en «Mis vacantes»."));

  private final ListMyNoticesUseCase notices;
  private final OperatorPolicyPort operators;

  private final GetSurveyStateUseCase survey;
  private final ClavarisProperties clavaris;
  private final FeatureFlagsPort flags;
  private final DecideExperienceProposalUseCase proposals;

  HomeController(
      ListMyNoticesUseCase notices,
      OperatorPolicyPort operators,
      GetSurveyStateUseCase survey,
      ClavarisProperties clavaris,
      FeatureFlagsPort flags,
      DecideExperienceProposalUseCase proposals) {
    this.proposals = proposals;
    this.flags = flags;
    this.notices = notices;
    this.operators = operators;
    this.survey = survey;
    this.clavaris = clavaris;
  }

  @GetMapping("/")
  String root(HttpServletRequest request, Model model) {
    if (request.getUserPrincipal() != null) {
      return "redirect:/app/home";
    }
    // Sin Clavaris configurado no se ofrece un registro que no lleva a ninguna parte.
    model.addAttribute("registrationAvailable", clavaris.registrationUrl().isPresent());
    return "app/landing";
  }

  // Las identidades las crea Clavaris, no JobSeeker (ADR-0020): aquí solo se envía a su registro.
  @GetMapping("/registro")
  String register() {
    return "redirect:" + clavaris.registrationUrl().orElse("/");
  }

  @GetMapping("/app/home")
  String home(HttpServletRequest request, Model model) {
    // El ActorFilter ya resolvió quién actúa; sin actor no hay página.
    Actor actor = CurrentActor.from(request).orElseThrow();
    model.addAttribute("accountId", actor.id().toString());
    model.addAttribute("capabilities", actor.capabilities());
    model.addAttribute("recruiter", actor.capabilities().contains(Capability.RECRUITER));
    model.addAttribute(
        "discovery", flags.isEnabledFor(FeatureFlags.TALENT_DISCOVERY_IDENTITY, actor.id()));
    model.addAttribute("hired", !proposals.pending(actor.id()).proposals().isEmpty());
    boolean operator = operators.isOperator(actor.id());
    model.addAttribute("operator", operator);
    // REQ-P-07: la invitación solo cuando toca; a los operadores no se les pregunta.
    model.addAttribute(
        "surveyDue",
        !operator && survey.execute(new GetSurveyStateQuery(actor.id())) == SurveyState.DUE);
    // BR-DATA-04: el login acaba de cancelar una eliminación; se avisa una vez y se olvida.
    HttpSession session = request.getSession(false);
    if (session != null && session.getAttribute(DELETION_CANCELLED) != null) {
      session.removeAttribute(DELETION_CANCELLED);
      model.addAttribute("deletionCancelled", true);
    }
    model.addAttribute(
        "notices",
        notices.execute(actor.id()).stream()
            .filter(n -> !n.read())
            .map(n -> NOTICE_TEXTS.getOrDefault(n.type().name(), n.type().name()))
            .toList());
    return "app/home";
  }

  @PostMapping("/app/notices/read")
  String markRead(HttpServletRequest request) {
    notices.markAllRead(CurrentActor.from(request).orElseThrow().id());
    return "redirect:/app/home";
  }
}
