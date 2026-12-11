package com.usac.jobseeker.auth.domain.model;

import static com.usac.jobseeker.auth.domain.model.NotificationCategory.ACCOUNT;
import static com.usac.jobseeker.auth.domain.model.NotificationCategory.APPLICATIONS;
import static com.usac.jobseeker.auth.domain.model.NotificationCategory.INVITATIONS;
import static com.usac.jobseeker.auth.domain.model.NotificationCategory.JOB_ALERTS;

/**
 * Los avisos dentro de la aplicación (BR-ACCT-16); el texto en español lo pone quien los muestra.
 * Cada uno dice en qué categoría de correo cae y si es obligatorio (ADR-0022, decisión 7): un aviso
 * obligatorio cambia lo que la persona puede hacer, así que su correo no se puede apagar.
 */
public enum NoticeType {
  MEMBERSHIP_APPROVED(ACCOUNT, true),
  MEMBERSHIP_REJECTED(ACCOUNT, true),
  REMOVED_FROM_COMPANY(ACCOUNT, true),
  BACKUP_REQUESTED(ACCOUNT, false),
  BACKUP_ACCEPTED(ACCOUNT, false),
  /** El respaldo salió de la empresa o va a eliminar su cuenta: hay que configurar otro. */
  BACKUP_REMOVED(ACCOUNT, false),
  POSTINGS_RECEIVED(ACCOUNT, false),
  POSTINGS_RETURNED(ACCOUNT, false),
  /** No había respaldo válido: las vacantes publicadas se cerraron. */
  POSTINGS_CLOSED(ACCOUNT, true),
  /** Un reclutador invita al candidato a un proceso nuevo (BR-VIS-10). */
  RECONTACT_INVITATION(INVITATIONS, false),
  INVITATION_ACCEPTED(INVITATIONS, false),
  /** Un reclutador pide contacto a un candidato que se le mostró como sugerido (BR-VIS-12). */
  CONTACT_REQUEST(INVITATIONS, false),
  /** El dueño de una vacante lo invita a postular aunque no cumpla sus reglas (BR-ELIG-09). */
  ELIGIBILITY_INVITATION(INVITATIONS, false),
  /** Cambió una postulación del candidato (BR-TRACK-02); el detalle está en su tracker. */
  APPLICATION_UPDATED(APPLICATIONS, false),
  /** El reclutador pide información adicional sobre una postulación (BR-FUP-01). */
  FOLLOW_UP_REQUEST(APPLICATIONS, false),
  /** El candidato respondió una solicitud de información (BR-FUP-04). */
  FOLLOW_UP_ANSWERED(APPLICATIONS, false),
  /**
   * Hay vacantes nuevas para una búsqueda guardada (REQ-C-02); el detalle está en la aplicación.
   */
  SAVED_SEARCH_DIGEST(JOB_ALERTS, false),
  /** Una transición de vacante que el dueño programó no se ejecutó (BR-JOB-16, BR-JOB-29). */
  SCHEDULED_TRANSITION_SKIPPED(ACCOUNT, false);

  private final NotificationCategory emailCategory;
  private final boolean alwaysSent;

  NoticeType(NotificationCategory category, boolean mandatory) {
    this.emailCategory = category;
    this.alwaysSent = mandatory;
  }

  public NotificationCategory category() {
    return emailCategory;
  }

  /** Si el correo de este aviso no se puede apagar. */
  public boolean mandatory() {
    return alwaysSent;
  }

  /**
   * Si varios seguidos se agrupan en uno (TD-061). Solo el cambio de una postulación: su texto es
   * genérico («hay novedades»), así que un segundo aviso sin leer no diría nada nuevo y solo
   * repetiría el correo cada vez que el reclutador mueve una tarjeta.
   */
  public boolean grouped() {
    return this == APPLICATION_UPDATED;
  }
}
