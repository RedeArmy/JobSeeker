package com.usac.jobseeker.auth.domain.model;

import java.util.Objects;

/**
 * Un documento legal en la versión que hay que aceptar (TD-052). El texto no vive aquí: se publica
 * fuera, ya revisado por un abogado, y `url` lleva a él.
 *
 * @param kind cuál de los dos
 * @param version la versión vigente, tal como se publicó
 * @param url dónde leerla
 */
public record LegalDocument(Kind kind, String version, String url) {

  public LegalDocument {
    Objects.requireNonNull(kind, "kind");
    Objects.requireNonNull(version, "version");
    Objects.requireNonNull(url, "url");
  }

  /** Los documentos que se aceptan. */
  public enum Kind {
    TERMS,
    PRIVACY
  }
}
