package com.usac.jobseeker.cv.domain.model;

/** Jornada y relación de un puesto (ADR-0035 D50); las dos son opcionales. */
public record PositionDetails(PositionSchedule schedule, PositionRelationship relationship) {

  public static final PositionDetails NONE = new PositionDetails(null, null);
}
