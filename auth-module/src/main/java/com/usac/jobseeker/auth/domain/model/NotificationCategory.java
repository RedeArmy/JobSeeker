package com.usac.jobseeker.auth.domain.model;

/**
 * Las categorías en que una persona puede apagar los correos (ADR-0022, decisión 7). Lo que se
 * apaga sigue visible dentro de la aplicación.
 */
public enum NotificationCategory {
  ACCOUNT,
  INVITATIONS,
  /** La usa el sub-paso 4 (estados de postulación y solicitudes de información). */
  APPLICATIONS,
  /** Las alertas de búsquedas guardadas (REQ-C-02). */
  JOB_ALERTS
}
