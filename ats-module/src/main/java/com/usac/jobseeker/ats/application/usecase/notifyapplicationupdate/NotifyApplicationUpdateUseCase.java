package com.usac.jobseeker.ats.application.usecase.notifyapplicationupdate;

/**
 * Convierte un cambio de estado de una postulación en un aviso para el candidato, que `auth` guarda
 * y entrega por correo (`tdd/notifications.md` §12). Es idempotente por evento.
 */
public interface NotifyApplicationUpdateUseCase {

  NotifyApplicationUpdateResult execute(NotifyApplicationUpdateCommand command);
}
