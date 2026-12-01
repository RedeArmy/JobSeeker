package com.usac.jobseeker.auth.infrastructure.adapter.in.web;

import com.usac.jobseeker.auth.application.usecase.exportmydata.ExportMyDataQuery;
import com.usac.jobseeker.auth.application.usecase.exportmydata.ExportMyDataUseCase;
import com.usac.jobseeker.common.domain.model.AccountId;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.security.Principal;
import java.util.UUID;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;

/**
 * La pantalla para descargar los propios datos (REQ-C-05). La descarga es un `POST` con CSRF: un
 * enlace de otra página no puede provocarla.
 */
@Controller
public class DataExportScreenController {

  private static final String PATH = "/app/account/export";

  private final ExportMyDataUseCase export;

  public DataExportScreenController(ExportMyDataUseCase export) {
    this.export = export;
  }

  @GetMapping(PATH)
  String page() {
    return "auth/export";
  }

  @PostMapping(PATH)
  void download(Principal principal, HttpServletResponse response) throws IOException {
    ExportArchive.send(
        export.execute(new ExportMyDataQuery(new AccountId(UUID.fromString(principal.getName())))),
        response);
  }
}
