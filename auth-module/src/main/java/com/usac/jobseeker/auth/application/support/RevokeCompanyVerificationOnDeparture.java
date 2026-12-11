package com.usac.jobseeker.auth.application.support;

import com.usac.jobseeker.auth.application.usecase.changerecruiterverification.ChangeRecruiterVerificationCommand;
import com.usac.jobseeker.auth.application.usecase.changerecruiterverification.ChangeRecruiterVerificationUseCase;
import com.usac.jobseeker.auth.domain.model.VerificationBasis;
import com.usac.jobseeker.auth.domain.model.VerificationKind;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.model.RecruiterVerification;
import com.usac.jobseeker.common.domain.model.VerificationMethod;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Quien se verificó **por su empresa** (correo corporativo o aval) deja de estarlo al salir de
 * ella: esa verificación probaba que trabajaba allí. La que concedió un operador se conserva,
 * porque no dependía de la empresa. Quien avaló a otros los deja para revisión, por la cascada de
 * {@link ChangeRecruiterVerificationUseCase}.
 */
public class RevokeCompanyVerificationOnDeparture implements VerificationOnDeparture {

  private final VerificationBasisStorePort bases;
  private final ChangeRecruiterVerificationUseCase change;

  public RevokeCompanyVerificationOnDeparture(
      VerificationBasisStorePort bases, ChangeRecruiterVerificationUseCase change) {
    this.bases = Objects.requireNonNull(bases, "bases");
    this.change = Objects.requireNonNull(change, "change");
  }

  @Override
  public void apply(AccountId account, UUID company, Instant now) {
    Optional<VerificationBasis> basis = bases.find(account);
    boolean dependsOnCompany =
        basis
            .filter(b -> b.kind() == VerificationKind.COMPANY)
            .filter(
                b ->
                    b.method() == VerificationMethod.CORPORATE_EMAIL
                        || b.method() == VerificationMethod.ENDORSEMENT)
            .filter(b -> company.equals(b.companyId()))
            .isPresent();
    if (dependsOnCompany) {
      change.execute(
          new ChangeRecruiterVerificationCommand(account, RecruiterVerification.UNVERIFIED));
    }
  }
}
