package com.usac.jobseeker.common.application.features;

/** Los estados de una bandera (ADR-0033). */
public enum FeatureFlagState {
  /** Nadie la ve. Es el estado con el que nace toda bandera. */
  OFF,
  /** Solo las cuentas de su lista: un piloto con la cohorte de validación. */
  PILOT,
  /** Todos la ven. */
  ON
}
