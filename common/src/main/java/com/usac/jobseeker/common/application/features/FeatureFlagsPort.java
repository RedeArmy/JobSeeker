package com.usac.jobseeker.common.application.features;

import com.usac.jobseeker.common.domain.model.AccountId;

/**
 * Pregunta si una función está encendida (ADR-0033). La implementa `app` sobre su tabla con una
 * caché corta; los módulos solo conocen este puerto. Una bandera desconocida responde apagada.
 */
public interface FeatureFlagsPort {

  /** Todas apagadas: para quien use un módulo sin `app` (una prueba). */
  FeatureFlagsPort NONE =
      new FeatureFlagsPort() {
        @Override
        public boolean isEnabled(String flag) {
          return false;
        }

        @Override
        public boolean isEnabledFor(String flag, AccountId account) {
          return false;
        }
      };

  /** Solo con la bandera en `ON`: sin una cuenta no hay piloto que consultar. */
  boolean isEnabled(String flag);

  /** Con la bandera en `ON`, o en `PILOT` y la cuenta en su lista. */
  boolean isEnabledFor(String flag, AccountId account);
}
