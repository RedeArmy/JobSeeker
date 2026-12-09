package com.usac.jobseeker.ats.application.support;

import com.usac.jobseeker.ats.application.usecase.uploadanswerfile.AnswerFileView;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Resuelve los archivos que nombran las respuestas de tipo archivo, para mostrarlos. */
public final class AnswerFileViews {

  private AnswerFileViews() {}

  /**
   * Los archivos que nombran los valores de respuestas de tipo archivo, por identificador. Un valor
   * que no es un identificador, o cuyo archivo ya no está, simplemente no sale.
   */
  public static Map<UUID, AnswerFileView> lookup(
      AnswerFileStorePort files, Collection<List<String>> fileAnswerValues) {
    Set<UUID> ids = new HashSet<>();
    for (List<String> value : fileAnswerValues) {
      idOf(value).ifPresent(ids::add);
    }
    Map<UUID, AnswerFileView> found = new HashMap<>();
    if (!ids.isEmpty()) {
      files.findAll(ids).forEach(f -> found.put(f.id(), AnswerFileView.of(f)));
    }
    return found;
  }

  /** El archivo de una respuesta de tipo archivo, o nulo si no hay. */
  public static AnswerFileView of(Map<UUID, AnswerFileView> found, List<String> value) {
    return idOf(value).map(found::get).orElse(null);
  }

  private static final int ONE_VALUE = 1;

  private static java.util.Optional<UUID> idOf(List<String> value) {
    // Una respuesta de archivo lleva un solo valor; otra cosa no es un archivo.
    if (value.size() != ONE_VALUE) {
      return java.util.Optional.empty();
    }
    try {
      return java.util.Optional.of(UUID.fromString(value.get(0)));
    } catch (IllegalArgumentException _) {
      return java.util.Optional.empty();
    }
  }
}
