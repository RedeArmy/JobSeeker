package com.usac.jobseeker.auth.infrastructure.adapter.in.web;

import com.usac.jobseeker.auth.application.usecase.exportmydata.ExportedFile;
import com.usac.jobseeker.auth.application.usecase.exportmydata.PersonalDataExport;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * El paquete que se descarga (REQ-C-05): `datos.json` con las secciones y, aparte, los archivos
 * subidos. Se escribe directo a la respuesta, archivo por archivo. Nunca se guarda en el servidor.
 */
final class ExportArchive {

  private static final String NAME = "mis-datos-jobseeker.zip";

  private ExportArchive() {}

  static void send(PersonalDataExport export, HttpServletResponse response) throws IOException {
    response.setContentType("application/zip");
    response.setHeader("Content-Disposition", "attachment; filename=\"" + NAME + "\"");
    // Datos personales: ni el navegador ni un intermediario los guardan.
    response.setHeader("Cache-Control", "no-store");
    write(export, response.getOutputStream());
  }

  static void write(PersonalDataExport export, OutputStream out) throws IOException {
    List<String> missing = new ArrayList<>();
    try (ZipOutputStream zip = new ZipOutputStream(out)) {
      for (ExportedFile file : export.files()) {
        var content = file.content().get();
        if (content.isEmpty()) {
          missing.add(file.name());
          continue;
        }
        entry(zip, "archivos/" + file.name(), content.get());
      }
      entry(zip, "datos.json", json(export, missing).getBytes(StandardCharsets.UTF_8));
    }
  }

  // Los nombres de sección son constantes del código y los valores ya son JSON de la base.
  private static String json(PersonalDataExport export, List<String> missing) {
    String sections =
        export.sections().entrySet().stream()
            .map(e -> "    " + quoted(e.getKey()) + ": " + e.getValue())
            .collect(Collectors.joining(",\n"));
    String unavailable =
        missing.stream().map(ExportArchive::quoted).collect(Collectors.joining(", "));
    return "{\n  \"generatedAt\": "
        + quoted(export.generatedAt().toString())
        + ",\n  \"filesNotAvailable\": ["
        + unavailable
        + "],\n  \"sections\": {\n"
        + sections
        + "\n  }\n}\n";
  }

  private static String quoted(String value) {
    return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
  }

  private static void entry(ZipOutputStream zip, String name, byte[] content) throws IOException {
    zip.putNextEntry(new ZipEntry(name));
    zip.write(content);
    zip.closeEntry();
  }
}
