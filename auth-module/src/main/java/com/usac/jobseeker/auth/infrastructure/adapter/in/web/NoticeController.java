package com.usac.jobseeker.auth.infrastructure.adapter.in.web;

import static com.usac.jobseeker.auth.infrastructure.adapter.in.web.AccountIds.caller;

import com.usac.jobseeker.auth.application.usecase.listmynotices.ListMyNoticesUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.security.Principal;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Mis avisos (BR-ACCT-16); leerlos por la API no los marca. */
@RestController
@Tag(name = "auth")
public class NoticeController {

  private final ListMyNoticesUseCase notices;

  public NoticeController(ListMyNoticesUseCase notices) {
    this.notices = notices;
  }

  @GetMapping("/api/v1/me/notices")
  @Operation(summary = "Mis avisos", security = @SecurityRequirement(name = "bearer"))
  @ApiResponse(responseCode = "200", description = "Los más recientes primero.")
  @CompanyResponses
  public List<NoticeView> myNotices(Principal principal) {
    return notices.execute(caller(principal)).stream()
        .map(n -> new NoticeView(n.type().name(), n.createdAt().toString(), n.read()))
        .toList();
  }

  /** Un aviso: el código; el texto lo pone cada interfaz. */
  @Schema(name = "Notice")
  public record NoticeView(String type, String createdAt, boolean read) {}
}
