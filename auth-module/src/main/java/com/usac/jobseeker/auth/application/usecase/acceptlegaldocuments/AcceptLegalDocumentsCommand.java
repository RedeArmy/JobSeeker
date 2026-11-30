package com.usac.jobseeker.auth.application.usecase.acceptlegaldocuments;

import com.usac.jobseeker.auth.domain.model.LegalDocument;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.List;
import java.util.Objects;

/**
 * La cuenta acepta los documentos que se le mostraron, con la versión de cada uno: así no acepta
 * una versión publicada entre que vio la pantalla y la envió.
 */
public record AcceptLegalDocumentsCommand(AccountId account, List<Shown> shown) {

  public AcceptLegalDocumentsCommand {
    Objects.requireNonNull(account, "account");
    shown = List.copyOf(shown);
  }

  /** Un documento tal como se mostró. */
  public record Shown(LegalDocument.Kind kind, String version) {}
}
