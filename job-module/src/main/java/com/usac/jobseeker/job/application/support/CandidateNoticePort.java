package com.usac.jobseeker.job.application.support;

import com.usac.jobseeker.common.domain.model.AccountId;

/**
 * Puerto de salida: el aviso a un candidato, que `auth` guarda y envía por correo según su
 * categoría (ADR-0022). Se une a la transacción de quien avisa.
 */
public interface CandidateNoticePort {

  void notify(AccountId candidate, String noticeType);
}
