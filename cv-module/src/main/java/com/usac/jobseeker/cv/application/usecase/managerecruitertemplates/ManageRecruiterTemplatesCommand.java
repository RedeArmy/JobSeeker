package com.usac.jobseeker.cv.application.usecase.managerecruitertemplates;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Arrays;
import java.util.Objects;
import java.util.UUID;

/** Lo que un reclutador hace con sus plantillas de marca (BR-CVGEN-01). */
public sealed interface ManageRecruiterTemplatesCommand {

  AccountId owner();

  record Create(
      AccountId owner,
      String name,
      String displayName,
      String primaryColor,
      String secondaryColor,
      String footer)
      implements ManageRecruiterTemplatesCommand {}

  record Update(
      AccountId owner,
      UUID id,
      String name,
      String displayName,
      String primaryColor,
      String secondaryColor,
      String footer,
      long expectedVersion)
      implements ManageRecruiterTemplatesCommand {}

  record Delete(AccountId owner, UUID id) implements ManageRecruiterTemplatesCommand {}

  record RemoveLogo(AccountId owner, UUID id) implements ManageRecruiterTemplatesCommand {}

  /** El contenido se copia: es un arreglo mutable que el caso de uso valida y escanea. */
  record SetLogo(AccountId owner, UUID id, byte[] content)
      implements ManageRecruiterTemplatesCommand {

    public SetLogo {
      Objects.requireNonNull(owner, "owner");
      Objects.requireNonNull(id, "id");
      content = content == null ? new byte[0] : content.clone();
    }

    @Override
    public byte[] content() {
      return content.clone();
    }

    @Override
    public boolean equals(Object other) {
      return other instanceof SetLogo(AccountId account, UUID target, byte[] bytes)
          && owner.equals(account)
          && id.equals(target)
          && Arrays.equals(content, bytes);
    }

    @Override
    public int hashCode() {
      return Objects.hash(owner, id, Arrays.hashCode(content));
    }

    @Override
    public String toString() {
      return "SetLogo[bytes=" + content.length + "]";
    }
  }
}
