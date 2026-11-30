package com.usac.jobseeker.cv.application.usecase.anonymizeexpiredaccountdeletions;

/** Puerto de entrada del lote de anonimización (BR-DATA-05); lo dispara un reloj. */
public interface AnonymizeExpiredAccountDeletionsUseCase {

  Result execute();

  /**
   * Una pasada.
   *
   * @param found cuentas vencidas que se encontraron
   * @param anonymized cuentas que esta pasada anonimizó
   * @param skipped cuentas que ya no estaban pendientes al ir a marcarlas
   * @param failed cuentas que fallaron y quedan para la próxima pasada
   */
  record Result(int found, int anonymized, int skipped, int failed) {}
}
