package com.usac.jobseeker.auth.application.usecase.exportmydata;

import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Un archivo de la persona. El contenido se lee al escribirlo, no antes, para no tener todos en
 * memoria; vacío si ahora no se puede leer.
 *
 * @param name la ruta dentro del paquete; sin datos que no sean de quien exporta
 */
public record ExportedFile(String name, Supplier<Optional<byte[]>> content) {
  public ExportedFile {
    Objects.requireNonNull(name, "name");
    Objects.requireNonNull(content, "content");
  }
}
