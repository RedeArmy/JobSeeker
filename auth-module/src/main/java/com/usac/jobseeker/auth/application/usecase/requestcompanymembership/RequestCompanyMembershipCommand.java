package com.usac.jobseeker.auth.application.usecase.requestcompanymembership;

import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.List;
import java.util.Objects;

/** Un reclutador pide pertenecer a una empresa por su nombre (BR-ACCT-12). */
public record RequestCompanyMembershipCommand(AccountId account, String companyName) {

  public static final int NAME_MAX = 120;

  public RequestCompanyMembershipCommand {
    Objects.requireNonNull(account, "account");
    // Espacios repetidos no deben crear una empresa distinta con el mismo nombre a la vista.
    companyName = companyName == null ? "" : companyName.strip().replaceAll("\\s+", " ");
    if (companyName.isEmpty() || companyName.length() > NAME_MAX) {
      throw new ValidationFailedException(
          List.of(
              new FieldViolation("companyName", companyName.isEmpty() ? "REQUIRED" : "TOO_LONG")));
    }
  }
}
