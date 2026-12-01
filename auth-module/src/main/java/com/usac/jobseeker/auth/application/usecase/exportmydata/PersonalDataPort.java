package com.usac.jobseeker.auth.application.usecase.exportmydata;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.List;
import java.util.Map;

/**
 * Lo que un módulo guarda sobre una persona (REQ-C-05). Lo implementa cada módulo con **sus**
 * tablas: `auth` no las conoce ni depende de ellos, por eso el puerto vive aquí y solo usa tipos
 * del JDK y de `common`.
 *
 * <p>Regla: solo datos de quien los pide. Nada que identifique a otra persona, ni lo que las reglas
 * de visibilidad le ocultan.
 */
public interface PersonalDataPort {

  /** Nombre de la sección y su valor ya en JSON. */
  Map<String, String> sections(AccountId account);

  /** Los archivos que la persona subió; vacío en los módulos que no guardan archivos. */
  default List<ExportedFile> files(AccountId account) {
    return List.of();
  }
}
