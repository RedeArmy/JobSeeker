package com.usac.jobseeker.ats.application.support;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Puerto de salida: el generador de CV de marca de `cv` (BR-CVGEN-01 a 04). `ats` decide a quién se
 * le puede generar —solo a un postulante de una vacante que el reclutador gestiona— y `cv`
 * comprueba la plantilla y arma el PDF sin alterar el perfil.
 */
public interface BrandedCvPort {

  /** El PDF de marca; lanza `NotFoundException` si la plantilla no es del reclutador. */
  Rendered render(
      AccountId recruiter, UUID templateId, AccountId candidate, boolean includeContact);

  /** Las plantillas del reclutador, solo las suyas. */
  List<Template> templatesOf(AccountId recruiter);

  record Template(UUID id, String name) {}

  /** Los bytes del PDF; el contenido se copia y nunca va a un log (BR-DATA-01). */
  record Rendered(byte[] content, String fileName) {

    public Rendered {
      Objects.requireNonNull(fileName, "fileName");
      content = Objects.requireNonNull(content, "content").clone();
    }

    @Override
    public byte[] content() {
      return content.clone();
    }

    @Override
    public boolean equals(Object other) {
      return other instanceof Rendered(byte[] bytes, String name)
          && fileName.equals(name)
          && Arrays.equals(content, bytes);
    }

    @Override
    public int hashCode() {
      return Objects.hash(fileName, Arrays.hashCode(content));
    }

    @Override
    public String toString() {
      return "Rendered[bytes=" + content.length + "]";
    }
  }
}
