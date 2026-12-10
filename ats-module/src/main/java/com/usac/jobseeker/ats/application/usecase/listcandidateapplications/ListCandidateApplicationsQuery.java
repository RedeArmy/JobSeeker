package com.usac.jobseeker.ats.application.usecase.listcandidateapplications;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;
import java.util.UUID;

/**
 * Las postulaciones de un candidato, las más recientes primero, o una sola de ellas. Es una
 * consulta interna para `tracker`, que ya comprobó que quien pregunta es ese candidato: `ats` no
 * vuelve a autorizar, pero una postulación ajena nunca se devuelve.
 *
 * <p>TD-080: sin tope, el coste del seguimiento crecía con toda la actividad de la persona, que no
 * tiene límite; `limit` y `offset` acotan la lectura de la lista y la de su historial. `one` lee
 * por identificador y no depende de la página en que caiga la postulación.
 *
 * @param limit cuántas como máximo
 * @param offset cuántas de las más recientes se saltan
 * @param onlyApplication si viene, solo esa postulación (y solo si es del candidato)
 */
public record ListCandidateApplicationsQuery(
    AccountId candidate, int limit, int offset, UUID onlyApplication) {

  /** Postulaciones que se devuelven cuando quien llama no pide otro tope. */
  public static final int DEFAULT_LIMIT = 200;

  public ListCandidateApplicationsQuery {
    Objects.requireNonNull(candidate, "candidate");
    if (limit <= 0) {
      throw new IllegalArgumentException("limit debe ser positivo");
    }
    if (offset < 0) {
      throw new IllegalArgumentException("offset no puede ser negativo");
    }
  }

  public static ListCandidateApplicationsQuery page(AccountId candidate, int limit, int offset) {
    return new ListCandidateApplicationsQuery(candidate, limit, offset, null);
  }

  public static ListCandidateApplicationsQuery all(AccountId candidate) {
    return page(candidate, DEFAULT_LIMIT, 0);
  }

  public static ListCandidateApplicationsQuery one(AccountId candidate, UUID applicationId) {
    return new ListCandidateApplicationsQuery(
        candidate, 1, 0, Objects.requireNonNull(applicationId, "applicationId"));
  }
}
