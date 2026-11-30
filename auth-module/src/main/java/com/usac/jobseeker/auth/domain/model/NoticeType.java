package com.usac.jobseeker.auth.domain.model;

/** Los avisos dentro de la aplicación (BR-ACCT-16); el texto en español lo pone la pantalla. */
public enum NoticeType {
  MEMBERSHIP_APPROVED,
  MEMBERSHIP_REJECTED,
  REMOVED_FROM_COMPANY,
  BACKUP_REQUESTED,
  BACKUP_ACCEPTED,
  /** El respaldo salió de la empresa o va a eliminar su cuenta: hay que configurar otro. */
  BACKUP_REMOVED,
  POSTINGS_RECEIVED,
  POSTINGS_RETURNED,
  /** No había respaldo válido: las vacantes publicadas se cerraron. */
  POSTINGS_CLOSED,
  /** Un reclutador invita al candidato a un proceso nuevo (BR-VIS-10). */
  RECONTACT_INVITATION,
  INVITATION_ACCEPTED
}
