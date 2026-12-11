package com.usac.jobseeker.cv.infrastructure.adapter.in.web;

import static com.usac.jobseeker.cv.infrastructure.adapter.in.web.WebInputs.caller;

import com.usac.jobseeker.auth.application.usecase.endorserecruiter.EndorseRecruiterCommand;
import com.usac.jobseeker.auth.application.usecase.endorserecruiter.EndorseRecruiterUseCase;
import com.usac.jobseeker.auth.application.usecase.getrecruiterverificationstatus.GetRecruiterVerificationStatusUseCase;
import com.usac.jobseeker.auth.application.usecase.getrecruiterverificationstatus.RecruiterVerificationStatus;
import com.usac.jobseeker.auth.application.usecase.requestrecruiteremailverification.RequestRecruiterEmailVerificationCommand;
import com.usac.jobseeker.auth.application.usecase.requestrecruiteremailverification.RequestRecruiterEmailVerificationUseCase;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.UpstreamUnavailableException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.model.RecruiterBadge;
import com.usac.jobseeker.cv.application.usecase.getapplicantprofiles.ApplicantProfile;
import com.usac.jobseeker.cv.application.usecase.getapplicantprofiles.GetApplicantProfilesQuery;
import com.usac.jobseeker.cv.application.usecase.getapplicantprofiles.GetApplicantProfilesUseCase;
import java.security.Principal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * «Mi verificación» del reclutador (ADR-0029 enmienda 1): su insignia, el correo de su empresa y
 * los avales a colegas. Vive en `cv` porque es quien sabe el nombre de los colegas; la decisión y
 * las reglas son de `auth`. Un error viaja como código fijo en la URL y la pantalla lo traduce a su
 * propio texto, nunca refleja lo que llegó (BR-DATA-01). Con la bandera apagada las acciones
 * responden `404` y la página solo muestra el estado.
 */
@Controller
public class RecruiterVerificationScreenController {

  private static final String SCREEN = "/app/recruiter-verification";
  private static final String REDIRECT = "redirect:" + SCREEN;

  private static final Map<String, String> ERRORS =
      Map.ofEntries(
          Map.entry("ALREADY_VERIFIED", "Tu cuenta ya está verificada."),
          Map.entry("NO_COMPANY", "Primero indica tu empresa y espera su aprobación."),
          Map.entry("NO_DOMAINS", "Tu empresa aún no tiene dominios de correo aprobados."),
          Map.entry("INVALID", "Escribe una dirección de correo válida."),
          Map.entry("WRONG_DOMAIN", "Esa dirección no es de un dominio aprobado para tu empresa."),
          Map.entry("TOO_MANY", "Pediste demasiados correos hoy: inténtalo mañana."),
          Map.entry("SELF", "No puedes avalarte a ti mismo."),
          Map.entry("NOT_ENDORSABLE", "Esa persona ya está verificada o no puede verificarse."),
          Map.entry("LIMIT_REACHED", "Ya diste el máximo de avales: retira uno para dar otro."),
          Map.entry("unavailable", "El envío de correo no está disponible por ahora."),
          Map.entry("gone", "Esa acción ya no está disponible."));

  private final GetRecruiterVerificationStatusUseCase status;
  private final RequestRecruiterEmailVerificationUseCase request;
  private final EndorseRecruiterUseCase endorsements;
  private final GetApplicantProfilesUseCase profiles;

  public RecruiterVerificationScreenController(
      GetRecruiterVerificationStatusUseCase status,
      RequestRecruiterEmailVerificationUseCase request,
      EndorseRecruiterUseCase endorse,
      GetApplicantProfilesUseCase profiles) {
    this.status = status;
    this.request = request;
    this.endorsements = endorse;
    this.profiles = profiles;
  }

  /** Un colega que se puede avalar, con el nombre que `cv` conoce. */
  record Colleague(UUID id, String name, String headline) {}

  @GetMapping(SCREEN)
  String page(
      Principal principal,
      @RequestParam(name = "error", required = false) String error,
      @RequestParam(name = "sent", required = false) String sent,
      Model model) {
    RecruiterVerificationStatus mine = status.execute(caller(principal));
    Map<UUID, ApplicantProfile> known =
        mine.unverifiedColleagues().isEmpty()
            ? Map.of()
            : profiles.execute(new GetApplicantProfilesQuery(mine.unverifiedColleagues())).stream()
                .collect(Collectors.toMap(ApplicantProfile::accountId, Function.identity()));
    List<Colleague> colleagues =
        mine.unverifiedColleagues().stream().map(a -> colleague(a, known.get(a.value()))).toList();
    model.addAttribute("state", mine.state().name());
    model.addAttribute("badge", label(mine.badge()));
    model.addAttribute("hasBadge", mine.badge() != RecruiterBadge.NONE);
    model.addAttribute(
        "method",
        mine.method() == null
            ? null
            : OperatorRecruiterScreenController.methodLabel(mine.method()));
    model.addAttribute("needsReview", mine.needsReview());
    model.addAttribute("inCompany", mine.inCompany());
    model.addAttribute("domains", mine.emailDomains());
    model.addAttribute("canEndorse", mine.canEndorse());
    model.addAttribute("given", mine.endorsementsGiven());
    model.addAttribute("max", mine.maxEndorsements());
    model.addAttribute("colleagues", colleagues);
    model.addAttribute("sent", sent != null);
    model.addAttribute("error", error == null ? null : ERRORS.get(error));
    return "cv/recruiter-verification";
  }

  @PostMapping(SCREEN + "/email")
  String requestEmail(
      Principal principal, @RequestParam(name = "address", required = false) String address) {
    try {
      request.execute(new RequestRecruiterEmailVerificationCommand(caller(principal), address));
    } catch (ValidationFailedException refused) {
      return REDIRECT + "?error=" + refused.violations().getFirst().code();
    } catch (UpstreamUnavailableException _) {
      return REDIRECT + "?error=unavailable";
    }
    return REDIRECT + "?sent=1";
  }

  @PostMapping(SCREEN + "/endorsements/{id}")
  String endorse(Principal principal, @PathVariable("id") String id) {
    try {
      endorsements.execute(new EndorseRecruiterCommand(caller(principal), account(id), false));
    } catch (ValidationFailedException refused) {
      return REDIRECT + "?error=" + refused.violations().getFirst().code();
    }
    return REDIRECT;
  }

  // Con la bandera apagada, o si el otro ya no es un colega: la acción ya no existe.
  @org.springframework.web.bind.annotation.ExceptionHandler(NotFoundException.class)
  String gone() {
    return REDIRECT + "?error=gone";
  }

  private static Colleague colleague(AccountId account, ApplicantProfile profile) {
    return new Colleague(
        account.value(),
        profile == null || profile.fullName() == null ? "Sin nombre" : profile.fullName(),
        profile == null ? null : profile.headline());
  }

  private static String label(RecruiterBadge badge) {
    return OperatorRecruiterScreenController.badgeLabel(badge);
  }

  private static AccountId account(String raw) {
    try {
      return new AccountId(UUID.fromString(raw));
    } catch (IllegalArgumentException _) {
      throw new NotFoundException();
    }
  }
}
