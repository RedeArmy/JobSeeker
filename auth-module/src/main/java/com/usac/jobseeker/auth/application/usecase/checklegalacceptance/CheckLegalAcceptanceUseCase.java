package com.usac.jobseeker.auth.application.usecase.checklegalacceptance;

import com.usac.jobseeker.auth.domain.model.LegalDocument;
import java.util.List;

/**
 * Puerto de entrada: los documentos vigentes que la cuenta aún no aceptó; vacía si no falta nada o
 * si no se exige ninguno.
 */
public interface CheckLegalAcceptanceUseCase {

  List<LegalDocument> execute(CheckLegalAcceptanceQuery query);
}
