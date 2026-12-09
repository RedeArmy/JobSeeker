package com.usac.jobseeker.ats.application.support;

import com.usac.jobseeker.ats.domain.model.ApplicationId;
import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Comprueba y vincula los archivos que una respuesta usa. Lo comparten el envío del formulario y la
 * respuesta a un follow-up: el valor de una respuesta de archivo es solo un identificador, así que
 * quien lo recibe debe asegurarse de que es un archivo **del propio candidato** y **sin usar**, o
 * un cliente podría adjuntar el de otra persona (BR-APPQ-01, ADR-0021 §3).
 */
public final class AnswerFileBinding {

  private AnswerFileBinding() {}

  /** Una respuesta de archivo: el campo donde se reporta un error y el archivo que nombra. */
  public record Use(String field, UUID fileId) {}

  /** Falla con un `INVALID_VALUE` por respuesta cuyo archivo no sirve, o repetido en otra. */
  public static void verify(AnswerFileStorePort files, AccountId owner, List<Use> uses) {
    if (uses.isEmpty()) {
      return;
    }
    Set<UUID> usable = files.usable(owner, uses.stream().map(Use::fileId).toList());
    Set<UUID> seen = new HashSet<>();
    List<FieldViolation> violations = new ArrayList<>();
    for (Use use : uses) {
      if (!usable.contains(use.fileId()) || !seen.add(use.fileId())) {
        violations.add(new FieldViolation(use.field(), "INVALID_VALUE"));
      }
    }
    if (!violations.isEmpty()) {
      throw new ValidationFailedException(violations);
    }
  }

  /**
   * Los vincula a la postulación. La sentencia es condicional: si entre la comprobación y aquí otra
   * respuesta usó alguno, devuelve menos y la transacción se deshace.
   */
  public static void attach(
      AnswerFileStorePort files,
      AccountId owner,
      ApplicationId application,
      List<Use> uses,
      Instant at) {
    if (uses.isEmpty()) {
      return;
    }
    List<UUID> ids = uses.stream().map(Use::fileId).toList();
    if (files.attach(owner, ids, application, at) != ids.size()) {
      throw new ValidationFailedException(List.of(new FieldViolation("answers", "INVALID_VALUE")));
    }
  }
}
