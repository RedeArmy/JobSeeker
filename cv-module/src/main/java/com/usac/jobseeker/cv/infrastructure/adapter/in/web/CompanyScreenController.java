package com.usac.jobseeker.cv.infrastructure.adapter.in.web;

import com.usac.jobseeker.auth.application.usecase.acceptbackup.AcceptBackupCommand;
import com.usac.jobseeker.auth.application.usecase.acceptbackup.AcceptBackupUseCase;
import com.usac.jobseeker.auth.application.usecase.configurebackup.ConfigureBackupCommand;
import com.usac.jobseeker.auth.application.usecase.configurebackup.ConfigureBackupUseCase;
import com.usac.jobseeker.auth.application.usecase.getmycompany.GetMyCompanyUseCase;
import com.usac.jobseeker.auth.application.usecase.getmycompany.MyCompany;
import com.usac.jobseeker.auth.application.usecase.leavecompany.LeaveCompanyUseCase;
import com.usac.jobseeker.auth.application.usecase.removebackup.RemoveBackupUseCase;
import com.usac.jobseeker.auth.application.usecase.requestcompanymembership.RequestCompanyMembershipCommand;
import com.usac.jobseeker.auth.application.usecase.requestcompanymembership.RequestCompanyMembershipUseCase;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.InvalidStateException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.usecase.getapplicantprofiles.ApplicantProfile;
import com.usac.jobseeker.cv.application.usecase.getapplicantprofiles.GetApplicantProfilesQuery;
import com.usac.jobseeker.cv.application.usecase.getapplicantprofiles.GetApplicantProfilesUseCase;
import java.security.Principal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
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
 * «Mi empresa y respaldo» (ADR-0024, tdd/company-backup.md §5). Vive en `cv` porque es quien tiene
 * los nombres de los colegas; las reglas son todas de `auth`, a la que se le pregunta por sus casos
 * de uso. Formularios normales con POST-redirección-GET.
 *
 * <p>Los nombres solo se piden para las cuentas que `auth` ya devolvió como colegas o implicadas en
 * un respaldo, nunca para un identificador que venga de la petición.
 */
@Controller
public class CompanyScreenController {

  private static final String PATH = "/app/company";
  private static final String BACK = "redirect:/app/company";

  // Los mensajes por código: lo que viaja en la URL es el código, nunca un texto.
  private static final Map<String, String> ERRORS =
      Map.of(
          "name", "Escribe el nombre de tu empresa (hasta 120 caracteres).",
          "state", "Esa acción no aplica a tu situación actual en la empresa.",
          "backup", "Esa persona no puede ser tu respaldo.",
          "gone", "Eso ya no está disponible. Revisa la página.",
          "unverified", "Para designar un respaldo necesitas estar verificado.");

  private final GetMyCompanyUseCase mine;
  private final Membership membership;
  private final Backups backups;
  private final GetApplicantProfilesUseCase profiles;

  public CompanyScreenController(
      GetMyCompanyUseCase mine,
      RequestCompanyMembershipUseCase request,
      LeaveCompanyUseCase leave,
      ConfigureBackupUseCase configure,
      RemoveBackupUseCase remove,
      AcceptBackupUseCase accept,
      GetApplicantProfilesUseCase profiles) {
    this.mine = mine;
    this.membership = new Membership(request, leave);
    this.backups = new Backups(configure, remove, accept);
    this.profiles = profiles;
  }

  @GetMapping(PATH)
  String show(
      Principal principal,
      @RequestParam(name = "error", required = false) String error,
      Model model) {
    MyCompany company = mine.execute(caller(principal));
    List<AccountId> involved = new ArrayList<>(company.colleagues());
    company.backup().ifPresent(b -> involved.add(b.account()));
    involved.addAll(company.backupRequests());
    involved.addAll(company.backingFor());
    Map<UUID, String> names = namesOf(involved);
    model.addAttribute("membership", company.membership().orElse(null));
    model.addAttribute(
        "active", company.membership().map(MyCompany.Membership::active).orElse(false));
    model.addAttribute("colleagues", people(company.colleagues(), names));
    model.addAttribute(
        "backup",
        company
            .backup()
            .map(b -> new Backup(nameOf(b.account(), names), b.accepted()))
            .orElse(null));
    model.addAttribute("requests", people(company.backupRequests(), names));
    model.addAttribute("backingFor", people(company.backingFor(), names));
    model.addAttribute("error", error == null ? null : ERRORS.get(error));
    return "cv/company";
  }

  @PostMapping(PATH)
  String join(
      Principal principal, @RequestParam(name = "companyName", required = false) String name) {
    try {
      membership.request().execute(new RequestCompanyMembershipCommand(caller(principal), name));
    } catch (ValidationFailedException _) {
      return BACK + "?error=name";
    }
    return BACK;
  }

  @PostMapping(PATH + "/leave")
  String leave(Principal principal) {
    membership.leave().execute(caller(principal));
    return BACK;
  }

  @PostMapping(PATH + "/backup")
  String choose(
      Principal principal, @RequestParam(name = "backupAccountId", required = false) String raw) {
    try {
      backups.configure().execute(new ConfigureBackupCommand(caller(principal), account(raw)));
    } catch (ValidationFailedException e) {
      boolean unverified = e.violations().stream().anyMatch(v -> "verification".equals(v.field()));
      return BACK + (unverified ? "?error=unverified" : "?error=backup");
    }
    return BACK;
  }

  @PostMapping(PATH + "/backup/removal")
  String removeBackup(Principal principal) {
    backups.remove().execute(caller(principal));
    return BACK;
  }

  @PostMapping(PATH + "/requests/{ownerId}/acceptance")
  String accept(Principal principal, @PathVariable("ownerId") String owner) {
    backups.accept().execute(new AcceptBackupCommand(caller(principal), account(owner)));
    return BACK;
  }

  // ---- errores: de vuelta a la página con su código ----

  @ExceptionHandler(InvalidStateException.class)
  String invalidState() {
    return BACK + "?error=state";
  }

  @ExceptionHandler(NotFoundException.class)
  String gone() {
    return BACK + "?error=gone";
  }

  @ExceptionHandler(ForbiddenCapabilityException.class)
  @ResponseStatus(HttpStatus.FORBIDDEN)
  String forbidden() {
    return "cv/company-forbidden";
  }

  // ---- auxiliares ----

  private Map<UUID, String> namesOf(List<AccountId> accounts) {
    if (accounts.isEmpty()) {
      return Map.of();
    }
    return profiles
        .execute(new GetApplicantProfilesQuery(accounts.stream().distinct().toList()))
        .stream()
        .collect(Collectors.toMap(ApplicantProfile::accountId, ApplicantProfile::fullName));
  }

  // Un reclutador sin perfil profesional todavía se distingue por el principio de su identificador.
  private static String nameOf(AccountId account, Map<UUID, String> names) {
    return names.getOrDefault(
        account.value(), "Reclutador " + account.value().toString().substring(0, 8));
  }

  private static List<Person> people(List<AccountId> accounts, Map<UUID, String> names) {
    return accounts.stream().map(a -> new Person(a.value(), nameOf(a, names))).toList();
  }

  // `sub` ya fue validado como UUID por el decodificador de la cadena.
  private static AccountId caller(Principal principal) {
    return new AccountId(UUID.fromString(principal.getName()));
  }

  private static AccountId account(String raw) {
    try {
      return new AccountId(UUID.fromString(raw == null ? "" : raw));
    } catch (IllegalArgumentException _) {
      throw new NotFoundException();
    }
  }

  /** Un colega en la pantalla. */
  record Person(UUID id, String name) {}

  /** Mi respaldo y si ya aceptó. */
  record Backup(String name, boolean accepted) {}

  private record Membership(RequestCompanyMembershipUseCase request, LeaveCompanyUseCase leave) {}

  private record Backups(
      ConfigureBackupUseCase configure, RemoveBackupUseCase remove, AcceptBackupUseCase accept) {}
}
