package com.usac.jobseeker.auth.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.auth.application.usecase.exportmydata.ExportMyDataUseCase;
import com.usac.jobseeker.auth.application.usecase.exportmydata.ExportedFile;
import com.usac.jobseeker.auth.application.usecase.exportmydata.PersonalDataExport;
import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.WriteListener;
import jakarta.servlet.http.HttpServletResponse;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.zip.ZipInputStream;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/** El paquete: JSON válido, los archivos aparte y los que faltan, anotados. */
class DataExportWebTest {

  private static Map<String, String> unzip(byte[] bytes) throws IOException {
    Map<String, String> entries = new LinkedHashMap<>();
    try (var zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
      for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
        entries.put(entry.getName(), new String(zip.readAllBytes(), StandardCharsets.UTF_8));
      }
    }
    return entries;
  }

  @Test
  void theArchiveHasValidJsonTheFilesAndSaysWhichAreMissing() throws IOException {
    var export =
        new PersonalDataExport(
            Instant.parse("2026-12-01T10:00:00Z"),
            Map.of("account", "[{\"name\":\"a \\\"b\\\"\"}]"),
            List.of(
                new ExportedFile("cv/1-mi \"cv\".pdf", () -> Optional.of("pdf".getBytes())),
                new ExportedFile("photo.png", Optional::empty)));
    var out = new ByteArrayOutputStream();

    ExportArchive.write(export, out);

    var entries = unzip(out.toByteArray());
    assertThat(entries.keySet()).containsExactly("archivos/cv/1-mi \"cv\".pdf", "datos.json");
    var json = JsonMapper.builder().build().readTree(entries.get("datos.json"));
    assertThat(json.path("generatedAt").asString()).isEqualTo("2026-12-01T10:00:00Z");
    assertThat(json.path("filesNotAvailable").get(0).asString()).isEqualTo("photo.png");
    assertThat(json.path("sections").path("account").get(0).path("name").asString())
        .isEqualTo("a \"b\"");
  }

  @Test
  void bothSurfacesExportTheCallersDataAsANonStoredAttachment() throws IOException {
    UUID caller = UUID.randomUUID();
    var asked = new java.util.ArrayList<UUID>();
    ExportMyDataUseCase export =
        query -> {
          asked.add(query.account().value());
          return new PersonalDataExport(Instant.EPOCH, Map.of(), List.of());
        };
    var headers = new LinkedHashMap<String, String>();
    var body = new ByteArrayOutputStream();

    new DataExportController(export).download(caller::toString, response(headers, body));
    new DataExportScreenController(export).download(caller::toString, response(headers, body));

    assertThat(asked).containsExactly(caller, caller);
    assertThat(headers)
        .containsEntry("Content-Type", "application/zip")
        .containsEntry("Cache-Control", "no-store")
        .containsEntry("Content-Disposition", "attachment; filename=\"mis-datos-jobseeker.zip\"");
    assertThat(body.size()).isPositive();
    assertThat(new DataExportScreenController(export).page()).isEqualTo("auth/export");
  }

  // Solo lo que el paquete usa de la respuesta.
  private HttpServletResponse response(Map<String, String> headers, ByteArrayOutputStream body) {
    ServletOutputStream out =
        new ServletOutputStream() {
          @Override
          public void write(int b) {
            body.write(b);
          }

          @Override
          public boolean isReady() {
            return true;
          }

          @Override
          public void setWriteListener(WriteListener listener) {
            // Escritura síncrona: no hay a quién avisar.
          }
        };
    return (HttpServletResponse)
        Proxy.newProxyInstance(
            getClass().getClassLoader(),
            new Class<?>[] {HttpServletResponse.class},
            (proxy, method, args) -> {
              if ("getOutputStream".equals(method.getName())) {
                return out;
              }
              if ("setContentType".equals(method.getName())) {
                headers.put("Content-Type", (String) args[0]);
              } else {
                headers.put((String) args[0], (String) args[1]);
              }
              return null;
            });
  }
}
