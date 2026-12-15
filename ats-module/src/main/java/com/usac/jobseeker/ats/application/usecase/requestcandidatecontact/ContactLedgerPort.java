package com.usac.jobseeker.ats.application.usecase.requestcandidatecontact;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.UUID;

/** Puerto de salida: lo que cada reclutador ya gastó de su cuota de contactos. */
public interface ContactLedgerPort {

  /** Serializa las solicitudes del reclutador hasta el fin de la transacción. */
  void lock(AccountId recruiter);

  /** Las solicitudes a sugeridos enviadas desde ese instante. */
  Sent since(AccountId recruiter, Instant from);

  /** Deja anotado que esa solicitud fue a alguien «No disponible» en el momento de enviarla. */
  void markToUnavailable(UUID invitationId);

  record Sent(int total, int toUnavailable) {}
}
