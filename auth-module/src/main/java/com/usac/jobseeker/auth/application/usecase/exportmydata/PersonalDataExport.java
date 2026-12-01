package com.usac.jobseeker.auth.application.usecase.exportmydata;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/** Todo lo exportado: las secciones en orden estable y los archivos. */
public record PersonalDataExport(
    Instant generatedAt, Map<String, String> sections, List<ExportedFile> files) {
  public PersonalDataExport {
    files = List.copyOf(files);
  }
}
