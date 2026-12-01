package com.usac.jobseeker.auth.domain.model;

/** Cómo va la entrega de un aviso por un canal (ADR-0022). `SENT` y `SKIPPED` son finales. */
public enum DeliveryStatus {
  PENDING,
  SENT,
  SKIPPED
}
