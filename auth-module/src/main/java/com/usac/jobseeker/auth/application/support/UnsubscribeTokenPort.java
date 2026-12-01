package com.usac.jobseeker.auth.application.support;

import com.usac.jobseeker.auth.domain.model.NotificationCategory;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Optional;

/**
 * Las fichas firmadas de la baja de un clic (ADR-0022, decisión 6). La ficha es la autorización:
 * quien abre el enlace desde un cliente de correo no tiene sesión.
 */
public interface UnsubscribeTokenPort {

  String issue(AccountId account, NotificationCategory category);

  /** Vacío ante cualquier ficha que no sea de esta aplicación, sin decir por qué. */
  Optional<Subject> verify(String token);

  /** A quién y de qué categoría da de baja una ficha. */
  record Subject(AccountId account, NotificationCategory category) {}
}
