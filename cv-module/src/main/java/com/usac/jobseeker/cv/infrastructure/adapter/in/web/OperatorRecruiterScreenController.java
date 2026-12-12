package com.usac.jobseeker.cv.infrastructure.adapter.in.web;

import com.usac.jobseeker.auth.application.usecase.getmycompany.GetMyCompanyUseCase;
import com.usac.jobseeker.auth.application.usecase.listrecruiters.ListRecruitersQuery;
import com.usac.jobseeker.auth.application.usecase.listrecruiters.ListRecruitersUseCase;
import com.usac.jobseeker.auth.application.usecase.listrecruiters.RecruiterPage;
import com.usac.jobseeker.auth.application.usecase.listrecruiters.RecruiterSummary;
import com.usac.jobseeker.auth.application.usecase.reviewrecruiter.ReviewRecruiterCommand;
import com.usac.jobseeker.auth.application.usecase.reviewrecruiter.ReviewRecruiterUseCase;
import com.usac.jobseeker.auth.application.usecase.verifyindependentrecruiter.VerifyIndependentRecruiterCommand;
import com.usac.jobseeker.auth.application.usecase.verifyindependentrecruiter.VerifyIndependentRecruiterUseCase;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.StaleStateException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.model.RecruiterBadge;
import com.usac.jobseeker.common.domain.model.RecruiterVerification;
import com.usac.jobseeker.common.domain.model.VerificationMethod;
import com.usac.jobseeker.cv.application.usecase.getapplicantprofiles.ApplicantProfile;
import com.usac.jobseeker.cv.application.usecase.getapplicantprofiles.GetApplicantProfilesQuery;
import com.usac.jobseeker.cv.application.usecase.getapplicantprofiles.GetApplicantProfilesUseCase;
import java.security.Principal;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * La verificación de reclutadores del operador (BR-ACCT-11, ADR-0029). Vive en `cv` porque es quien
 * sabe el nombre y el titular de una cuenta; los permisos, el cambio y su auditoría son de `auth`.
 * Solo muestra identidad profesional y empresa: ningún dato de contacto.
 */
@Controller
public class OperatorRecruiterScreenController {

  private static final String PATH = "/app/operator/recruiters";
  private static final String STATUS = "status";
  private static final int PAGE_SIZE = 20;
  private static final DateTimeFormatter UTC_DAY =
      DateTimeFormatter.ISO_LOCAL_DATE.withZone(ZoneOffset.UTC);

  // Lo que viaja en la URL es el código, nunca un texto.
  private static final Map<String, String> ERRORS =
      Map.of(
          "self", "No puedes decidir sobre tu propia cuenta.",
          "stale", "Otra persona cambió esa cuenta mientras la veías. Revisa su estado.",
          "gone", "Esa cuenta ya no es de reclutador.",
          "company",
              "Esa cuenta pertenece a una empresa: se verifica como parte de ella, no como independiente.");

  private final ListRecruitersUseCase list;
  private final ReviewRecruiterUseCase review;
  private final GetApplicantProfilesUseCase profiles;
  private final GetMyCompanyUseCase companies;
  private final VerifyIndependentRecruiterUseCase independents;

  public OperatorRecruiterScreenController(
      ListRecruitersUseCase list,
      ReviewRecruiterUseCase review,
      GetApplicantProfilesUseCase profiles,
      GetMyCompanyUseCase companies,
      VerifyIndependentRecruiterUseCase independents) {
    this.list = list;
    this.review = review;
    this.profiles = profiles;
    this.companies = companies;
    this.independents = independents;
  }

  /** Una cuenta, con lo que sirve para decidir. */
  record Row(
      UUID id,
      String name,
      String headline,
      String company,
      String since,
      boolean self,
      String badge,
      String method,
      boolean needsReview) {}

  @GetMapping(PATH)
  String page(
      Principal principal,
      @RequestParam(name = STATUS, required = false) String status,
      @RequestParam(name = "page", required = false) Integer page,
      @RequestParam(name = "error", required = false) String error,
      Model model) {
    AccountId operator = caller(principal);
    RecruiterVerification shown = verificationOf(status);
    int number = page == null ? 0 : Math.clamp(page, 0, ListRecruitersQuery.MAX_PAGE);
    RecruiterPage found = list.execute(new ListRecruitersQuery(operator, shown, number, PAGE_SIZE));
    Map<UUID, ApplicantProfile> known =
        profiles
            .execute(
                new GetApplicantProfilesQuery(
                    found.items().stream().map(RecruiterSummary::account).toList()))
            .stream()
            .collect(Collectors.toMap(ApplicantProfile::accountId, Function.identity()));
    model.addAttribute(
        "rows",
        found.items().stream().map(r -> row(r, known.get(r.account().value()), operator)).toList());
    model.addAttribute(STATUS, shown.name());
    model.addAttribute("previous", number > 0 ? number - 1 : null);
    model.addAttribute("next", found.hasNext() ? number + 1 : null);
    model.addAttribute("error", error == null ? null : ERRORS.get(error));
    return "cv/operator-recruiters";
  }

  @PostMapping(PATH + "/{id}/verification")
  String decide(
      Principal principal,
      @PathVariable("id") String id,
      @RequestParam(name = "decision") RecruiterVerification decision,
      @RequestParam(name = STATUS, required = false) String status) {
    String back = "redirect:" + PATH + "?status=" + verificationOf(status).name();
    try {
      review.execute(new ReviewRecruiterCommand(caller(principal), accountId(id), decision));
    } catch (ValidationFailedException _) {
      return back + "&error=self";
    } catch (StaleStateException _) {
      return back + "&error=stale";
    }
    return back;
  }

  // ADR-0029 enmienda 1: un operador concede la insignia de independiente. Si la cuenta pertenece a
  // una empresa se rechaza con un código que la pantalla traduce.
  @PostMapping(PATH + "/{id}/independent")
  String independent(
      Principal principal,
      @PathVariable("id") String id,
      @RequestParam(name = STATUS, required = false) String status) {
    String back = "redirect:" + PATH + "?status=" + verificationOf(status).name();
    try {
      independents.execute(new VerifyIndependentRecruiterCommand(caller(principal), accountId(id)));
    } catch (ValidationFailedException refused) {
      boolean self = refused.violations().stream().anyMatch(v -> v.code().startsWith("SELF"));
      return back + (self ? "&error=self" : "&error=company");
    } catch (StaleStateException _) {
      return back + "&error=stale";
    }
    return back;
  }

  // Para quien no es operador la pantalla no existe (BR-ACCT-11); una cuenta que dejó de ser
  // reclutadora responde igual.
  @ExceptionHandler(NotFoundException.class)
  @ResponseStatus(HttpStatus.NOT_FOUND)
  String notFound() {
    return "cv/operator-not-found";
  }

  private Row row(RecruiterSummary recruiter, ApplicantProfile profile, AccountId operator) {
    var membership = companies.execute(recruiter.account()).membership();
    return new Row(
        recruiter.account().value(),
        profile == null || profile.fullName() == null ? null : profile.fullName(),
        profile == null ? null : profile.headline(),
        membership
            .map(m -> m.companyName() + (m.active() ? "" : " (pertenencia sin aprobar)"))
            .orElse(null),
        UTC_DAY.format(recruiter.since()),
        recruiter.account().equals(operator),
        badgeLabel(recruiter.badge()),
        recruiter.method() == null ? null : methodLabel(recruiter.method()),
        recruiter.needsReview());
  }

  static String badgeLabel(RecruiterBadge badge) {
    return switch (badge) {
      case COMPANY -> "Empresa verificada";
      case INDEPENDENT -> "Independiente verificado";
      case NONE -> "Sin insignia";
    };
  }

  static String methodLabel(VerificationMethod method) {
    return switch (method) {
      case OPERATOR -> "por un operador";
      case CORPORATE_EMAIL -> "por correo corporativo";
      case ENDORSEMENT -> "por el aval de un colega";
      case INDEPENDENT_OPERATOR -> "como independiente, por un operador";
    };
  }

  // Un estado que no se reconoce es la cola pendiente: es un enlace, no un formulario.
  private static RecruiterVerification verificationOf(String raw) {
    for (RecruiterVerification value : RecruiterVerification.values()) {
      if (value.name().equals(raw)) {
        return value;
      }
    }
    return RecruiterVerification.UNVERIFIED;
  }

  private static AccountId accountId(String raw) {
    try {
      return new AccountId(UUID.fromString(raw));
    } catch (IllegalArgumentException _) {
      throw new NotFoundException();
    }
  }

  private static AccountId caller(Principal principal) {
    return new AccountId(UUID.fromString(principal.getName()));
  }
}
