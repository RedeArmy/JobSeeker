package com.usac.jobseeker.auth.application.usecase.exportmydata;

/** Portabilidad de los datos propios (REQ-C-05, NFR-PRIV-02): se entrega al momento. */
public interface ExportMyDataUseCase {
  PersonalDataExport execute(ExportMyDataQuery query);
}
