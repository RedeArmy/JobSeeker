package com.usac.jobseeker.auth.infrastructure.adapter.in.web;

import static com.usac.jobseeker.auth.infrastructure.adapter.in.web.AccountIds.caller;
import static com.usac.jobseeker.auth.infrastructure.adapter.in.web.AccountIds.target;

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
import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.security.Principal;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * La empresa y el respaldo del reclutador que llama (ADR-0024, tdd/company-backup.md §5). Solo
 * identificadores de cuenta: los nombres no son de `auth`.
 */
@RestController
@Tag(name = "auth")
public class CompanyController {

  private static final String COMPANY_PATH = "/api/v1/me/company";
  private static final String DONE = "204";
  private static final String BACKUP = "/api/v1/me/backup";
  private static final String BEARER = "bearer";

  private final Membership membership;
  private final Backups backups;

  public CompanyController(
      GetMyCompanyUseCase get,
      RequestCompanyMembershipUseCase request,
      LeaveCompanyUseCase leave,
      ConfigureBackupUseCase configure,
      RemoveBackupUseCase remove,
      AcceptBackupUseCase accept) {
    this.membership = new Membership(get, request, leave);
    this.backups = new Backups(configure, remove, accept);
  }

  @GetMapping(COMPANY_PATH)
  @Operation(
      summary = "Mi empresa y mi respaldo",
      description =
          "La solicitud o pertenencia, los colegas que pueden respaldarme, mi respaldo, las"
              + " peticiones que me hacen y a quiénes respaldo (BR-ACCT-12 y 13).",
      security = @SecurityRequirement(name = BEARER))
  @ApiResponse(responseCode = "200", description = "Lo que se ve de la empresa.")
  @CompanyResponses
  public CompanyView company(Principal principal) {
    return CompanyView.from(membership.get().execute(caller(principal)));
  }

  @PostMapping(COMPANY_PATH)
  @ResponseStatus(HttpStatus.ACCEPTED)
  @Operation(
      summary = "Pedir pertenecer a una empresa",
      description = "Queda pendiente de que un operador la apruebe (BR-ACCT-12).",
      security = @SecurityRequirement(name = BEARER))
  @ApiResponse(responseCode = "202", description = "Solicitud registrada.")
  @CompanyResponses
  public void requestMembership(Principal principal, @RequestBody CompanyName body) {
    membership
        .request()
        .execute(new RequestCompanyMembershipCommand(caller(principal), body.companyName()));
  }

  @DeleteMapping(COMPANY_PATH)
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Operation(
      summary = "Dejar mi empresa",
      description =
          "Las vacantes publicadas y cerradas de la empresa pasan al respaldo aceptado; sin él, las"
              + " publicadas se cierran (BR-ACCT-14, BR-JOB-24).",
      security = @SecurityRequirement(name = BEARER))
  @ApiResponse(responseCode = DONE, description = "Fuera de la empresa.")
  @CompanyResponses
  public void leaveCompany(Principal principal) {
    membership.leave().execute(caller(principal));
  }

  @PutMapping(BACKUP)
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Operation(
      summary = "Elegir mi reclutador de respaldo",
      description =
          "Un colega de la misma empresa; vale cuando lo acepta (BR-ACCT-13). Quien designa debe"
              + " estar verificado; si no, `422` con `verification` `REQUIRED` (ADR-0029).",
      security = @SecurityRequirement(name = BEARER))
  @ApiResponse(responseCode = DONE, description = "Designado, pendiente de que acepte.")
  @CompanyResponses
  public void configureBackup(Principal principal, @RequestBody BackupChoice body) {
    if (body.backupAccountId() == null) {
      throw new ValidationFailedException(
          List.of(new FieldViolation("backupAccountId", "REQUIRED")));
    }
    backups
        .configure()
        .execute(
            new ConfigureBackupCommand(caller(principal), new AccountId(body.backupAccountId())));
  }

  @DeleteMapping(BACKUP)
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Operation(summary = "Quitar mi respaldo", security = @SecurityRequirement(name = BEARER))
  @ApiResponse(responseCode = DONE, description = "Sin respaldo.")
  @CompanyResponses
  public void removeBackup(Principal principal) {
    backups.remove().execute(caller(principal));
  }

  @PostMapping("/api/v1/me/backup-requests/{ownerId}/acceptance")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Operation(
      summary = "Aceptar ser respaldo",
      description = "Solo el designado; para cualquier otro, `404`.",
      security = @SecurityRequirement(name = BEARER))
  @ApiResponse(responseCode = DONE, description = "Aceptado.")
  @CompanyResponses
  public void acceptBackup(Principal principal, @PathVariable String ownerId) {
    backups.accept().execute(new AcceptBackupCommand(caller(principal), target(ownerId)));
  }

  /** El nombre de la empresa pedida. */
  @Schema(name = "CompanyName")
  public record CompanyName(@Schema(example = "Acme Talento") String companyName) {}

  /** El colega elegido. */
  @Schema(name = "BackupChoice")
  public record BackupChoice(java.util.UUID backupAccountId) {}

  /** Lo que un reclutador ve de su empresa. */
  @Schema(name = "MyCompany")
  public record CompanyView(
      @Schema(description = "Vacío si no pidió ninguna.") String companyName,
      @Schema(description = "`PENDING` o `ACTIVE`; vacío sin solicitud.") String status,
      List<String> colleagues,
      String backupAccountId,
      @Schema(description = "Si el respaldo ya aceptó.") boolean backupAccepted,
      List<String> backupRequests,
      List<String> backingFor) {

    static CompanyView from(MyCompany c) {
      return new CompanyView(
          c.membership().map(MyCompany.Membership::companyName).orElse(null),
          c.membership().map(MyCompany.Membership::status).orElse(null),
          ids(c.colleagues()),
          c.backup().map(b -> b.account().toString()).orElse(null),
          c.backup().map(MyCompany.Backup::accepted).orElse(false),
          ids(c.backupRequests()),
          ids(c.backingFor()));
    }

    private static List<String> ids(List<AccountId> accounts) {
      return accounts.stream().map(AccountId::toString).toList();
    }
  }

  private record Membership(
      GetMyCompanyUseCase get,
      RequestCompanyMembershipUseCase request,
      LeaveCompanyUseCase leave) {}

  private record Backups(
      ConfigureBackupUseCase configure, RemoveBackupUseCase remove, AcceptBackupUseCase accept) {}
}
