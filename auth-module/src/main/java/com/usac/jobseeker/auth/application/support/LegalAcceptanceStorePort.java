package com.usac.jobseeker.auth.application.support;

import com.usac.jobseeker.auth.domain.model.LegalDocument;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.Collection;

/** Puerto de salida de las aceptaciones de documentos legales. */
public interface LegalAcceptanceStorePort {

  /** Si la cuenta aceptó ya todos esos documentos, cada uno en su versión. */
  boolean acceptedAll(AccountId account, Collection<LegalDocument> documents);

  /** Registra la aceptación; aceptar otra vez la misma versión no cambia la fecha original. */
  void record(AccountId account, Collection<LegalDocument> documents, Instant at);
}
