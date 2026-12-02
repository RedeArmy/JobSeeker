package com.usac.jobseeker.auth.infrastructure.adapter.in.web;

import com.usac.jobseeker.auth.application.usecase.unsubscribefromnotifications.UnsubscribeFromNotificationsUseCase;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * La baja de un clic del enlace del correo (ADR-0022, decisión 6), pública y sin sesión: la ficha
 * firmada es la autorización.
 *
 * <p>El `GET` solo muestra la confirmación y no cambia nada, para que un antivirus o un cliente de
 * correo que abre los enlaces no dé de baja a nadie. El `POST` aplica la baja y sirve tanto al
 * formulario de esa página como al cliente de correo (RFC 8058, cuerpo `List-Unsubscribe=One-Click`
 * y la ficha en la propia dirección). Queda fuera de CSRF porque el cliente de correo no tiene
 * sesión ni token que enviar.
 */
@Controller
public class UnsubscribeController {

  public static final String PATH = "/notificaciones/baja";

  private final UnsubscribeFromNotificationsUseCase unsubscribe;

  public UnsubscribeController(UnsubscribeFromNotificationsUseCase unsubscribe) {
    this.unsubscribe = unsubscribe;
  }

  @GetMapping(PATH)
  String confirm(@RequestParam(name = "t", required = false) String token, Model model) {
    Optional<String> category = unsubscribe.inspect(token);
    if (category.isEmpty()) {
      return "auth/unsubscribe-invalid";
    }
    model.addAttribute("token", token);
    model.addAttribute("category", category.get());
    return "auth/unsubscribe";
  }

  // Una ficha inválida no dice por qué (formato, cuenta o firma): 400 con la misma página.
  @PostMapping(PATH)
  String apply(
      @RequestParam(name = "t", required = false) String token,
      Model model,
      HttpServletResponse response) {
    Optional<String> category = unsubscribe.execute(token);
    if (category.isEmpty()) {
      response.setStatus(HttpStatus.BAD_REQUEST.value());
      return "auth/unsubscribe-invalid";
    }
    model.addAttribute("category", category.get());
    return "auth/unsubscribed";
  }
}
