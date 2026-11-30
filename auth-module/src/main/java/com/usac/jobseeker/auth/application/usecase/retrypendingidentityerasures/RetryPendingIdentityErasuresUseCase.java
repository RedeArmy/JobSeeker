package com.usac.jobseeker.auth.application.usecase.retrypendingidentityerasures;

/** Puerto de entrada: volver a pedir a Clavaris los borrados que siguen pendientes (BR-DATA-06). */
public interface RetryPendingIdentityErasuresUseCase {

  Result execute();

  /** Cuántos había pendientes, cuántos quedaron hechos y cuántos siguen. */
  record Result(int found, int erased, int stillPending) {}
}
