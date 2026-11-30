package com.usac.jobseeker.auth.application.usecase.getmycompany;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.List;
import java.util.Optional;

/**
 * Lo que un reclutador ve de su empresa, en tipos propios: otro módulo pinta la pantalla y no puede
 * nombrar el dominio de `auth` (ARCH-04). Solo identificadores: los nombres los pone quien pinta
 * (`cv`), que es quien los tiene (BR-DATA-01).
 *
 * @param membership la solicitud o pertenencia viva
 * @param colleagues miembros que pueden ser su respaldo (BR-ACCT-13)
 * @param backup su respaldo, aceptado o pendiente
 * @param backupRequests quienes le piden ser su respaldo y esperan respuesta
 * @param backingFor quienes ya lo tienen como respaldo aceptado
 */
public record MyCompany(
    Optional<Membership> membership,
    List<AccountId> colleagues,
    Optional<Backup> backup,
    List<AccountId> backupRequests,
    List<AccountId> backingFor) {

  public MyCompany {
    colleagues = List.copyOf(colleagues);
    backupRequests = List.copyOf(backupRequests);
    backingFor = List.copyOf(backingFor);
  }

  /**
   * @param active si un operador ya la aprobó
   */
  public record Membership(String companyName, boolean active) {

    /** `PENDING` o `ACTIVE`, como lo publica la API. */
    public String status() {
      return active ? "ACTIVE" : "PENDING";
    }
  }

  /** El respaldo y si ya aceptó. */
  public record Backup(AccountId account, boolean accepted) {}
}
